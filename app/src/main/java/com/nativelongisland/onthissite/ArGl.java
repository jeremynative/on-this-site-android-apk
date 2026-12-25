package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import com.google.ar.core.Coordinates2d;
import com.google.ar.core.Frame;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Minimal OpenGL ES 2 drawing for the AR view: the camera feed behind
 * everything, placed 3D things (flags, banners, arrows), and alpha-blended textured quads
 * (photos, cards, orbs, floor rings, stickers) in front. Must only be used on
 * the GL thread.
 */
final class ArGl {
    private static final String BACKGROUND_VERTEX =
        "attribute vec4 a_Position;\n"
            + "attribute vec2 a_TexCoord;\n"
            + "varying vec2 v_TexCoord;\n"
            + "void main() { gl_Position = a_Position; v_TexCoord = a_TexCoord; }\n";
    private static final String BACKGROUND_FRAGMENT =
        "#extension GL_OES_EGL_image_external : require\n"
            + "precision mediump float;\n"
            + "varying vec2 v_TexCoord;\n"
            + "uniform samplerExternalOES u_Texture;\n"
            + "void main() { gl_FragColor = texture2D(u_Texture, v_TexCoord); }\n";
    // The ultrawide's pictures: copied whole from the camera's texture, then shown from the copy.
    // Full precision for the texture coordinates (a 2336-pixel picture).
    private static final String WIDE_VERTEX =
        "attribute vec4 a_Position;\n"
            + "attribute vec2 a_TexCoord;\n"
            + "varying highp vec2 v_TexCoord;\n"
            + "void main() { gl_Position = a_Position; v_TexCoord = a_TexCoord; }\n";
    // High precision where the GPU has it in fragment shaders.
    private static final String WIDE_FRAGMENT_COORD =
        "#ifdef GL_FRAGMENT_PRECISION_HIGH\n"
            + "varying highp vec2 v_TexCoord;\n"
            + "#else\n"
            + "varying mediump vec2 v_TexCoord;\n"
            + "#endif\n";
    private static final String WIDE_COPY_FRAGMENT =
        "#extension GL_OES_EGL_image_external : require\n"
            + "precision mediump float;\n"
            + WIDE_FRAGMENT_COORD
            + "uniform samplerExternalOES u_Texture;\n"
            + "void main() { gl_FragColor = texture2D(u_Texture, v_TexCoord); }\n";
    private static final String WIDE_SHOW_FRAGMENT =
        "precision mediump float;\n"
            + WIDE_FRAGMENT_COORD
            + "uniform sampler2D u_Texture;\n"
            + "void main() { gl_FragColor = texture2D(u_Texture, v_TexCoord); }\n";
    // Occlusion (setOcclusion): how far (0 to 1) the real world, by the camera's depth, stands in
    // front of this fragment. The depth is the main lens's view: found by where the fragment is
    // on the screen when the screen is that view, or by the main lens's view of the fragment
    // (v_MainClip) when the screen is another's (.6) or a video's differently framed picture.
    // u_Slack widens the margin: 1 for 3D things, more for a sticker lying flat on a wall or floor,
    // whose own surface is noisy in the depth and must never cut it away (Jeremy, 2026-12-11: stickers
    // went "below the wall" and glitched after .6 occlusion came in); only what clearly stands in
    // front of that surface (a person, a corner, the next room's wall) hides it.
    // Each point looks at the four depth readings round it and blends their answers, so an edge
    // is soft instead of stepping in blocks (the depth is 160 by 90 for the whole view).
    // u_House (a wigwam, Jeremy 2026-12-16: "the real world object blocker is really glitching out
    // and you shouldnt see the outside objects in the wigwam"): a real thing standing where the
    // house stands never hides it. The room is often no bigger than the wigwam, and its walls,
    // ceiling and furniture cut through the far side and the roof wherever the depth read them
    // as nearer. Only what stands outside it, in front of it, still does. v_House is the point in
    // the house's own measures (1 at its walls and its top), u_House.xyz the depth's eye in them.
    // The floor close round it doesn't hide it either (wide): its foot is where the floor's noise bites.
    private static final String HIDDEN =
        "uniform float u_Slack;\n"
            + "uniform vec4 u_House;\n"
            + "uniform vec2 u_DepthSize;\n"
            + "varying vec3 v_House;\n"
            + "float hiddenBy(vec2 at) {\n"
            + "  vec4 d = texture2D(u_Depth, at);\n"
            + "  float real = (d.r * 255.0 + d.a * 65280.0) * 0.001;\n"
            + "  if (real <= 0.05) return 0.0;\n"
            + "  float margin = (0.08 + 0.03 * real) * max(u_Slack, 1.0);\n"
            + "  float hide = smoothstep(real + 0.5 * margin, real + 1.5 * margin, v_Depth);\n"
            + "  if (u_House.w > 0.5) {\n"
            + "    vec3 q = mix(u_House.xyz, v_House, real / v_Depth);\n"
            + "    float wide = 0.3 * (1.0 - smoothstep(0.03, 0.07, q.y));\n"
            + "    hide *= max(smoothstep(0.98 + wide, 1.12 + wide, length(q.xz)), smoothstep(1.15, 1.35, q.y));\n"
            + "  }\n"
            + "  return hide;\n"
            + "}\n"
            + "float hidden() {\n"
            + "  if (u_Occlude < 0.5 || v_Depth < 0.4) return 0.0;\n"
            + "  vec3 v = vec3(gl_FragCoord.x * u_DepthMapX.w, 1.0 - gl_FragCoord.y * u_DepthMapY.w, 1.0);\n"
            + "  if (u_DepthFromMain > 0.5) {\n"
            + "    if (v_MainClip.z <= 0.0) return 0.0;\n"
            + "    vec2 n = v_MainClip.xy / v_MainClip.z * 0.5 + 0.5;\n"
            + "    v = vec3(n.x, 1.0 - n.y, 1.0);\n"
            + "  }\n"
            + "  vec2 at = vec2(dot(u_DepthMapX.xyz, v), dot(u_DepthMapY.xyz, v));\n"
            + "  if (u_DepthFromMain > 0.5 && (at.x < 0.0 || at.x > 1.0 || at.y < 0.0 || at.y > 1.0)) return 0.0;\n"
            + "  vec2 cell = at * u_DepthSize - 0.5;\n"
            + "  vec2 part = fract(cell);\n"
            + "  vec2 low = (floor(cell) + 0.5) / u_DepthSize;\n"
            + "  vec2 step1 = 1.0 / u_DepthSize;\n"
            + "  return mix(mix(hiddenBy(low), hiddenBy(low + vec2(step1.x, 0.0)), part.x),\n"
            + "    mix(hiddenBy(low + vec2(0.0, step1.y)), hiddenBy(low + step1), part.x), part.y);\n"
            + "}\n";
    // The point in the house's measures (HIDDEN), for both vertex shaders.
    private static final String HOUSE_VERTEX =
        "uniform vec4 u_HouseX;\n"
            + "uniform vec4 u_HouseY;\n"
            + "uniform vec4 u_HouseZ;\n"
            + "varying vec3 v_House;\n";
    private static final String HOUSE_POINT = "  v_House = vec3(dot(u_HouseX, world), dot(u_HouseY, world), dot(u_HouseZ, world));\n";
    // A flat picture (a placed sticker) is hidden behind real walls like the 3D things.
    private static final String QUAD_VERTEX =
        "uniform mat4 u_Mvp;\n"
            + "uniform mat4 u_Model;\n"
            + "uniform vec3 u_ViewEye;\n"
            + "uniform vec3 u_Forward;\n"
            + "uniform mat4 u_MainViewProjection;\n"
            + "uniform vec4 u_Clip;\n"
            + "attribute vec4 a_Position;\n"
            + "attribute vec2 a_TexCoord;\n"
            + "varying vec2 v_TexCoord;\n"
            + "varying float v_Depth;\n"
            + "varying vec3 v_MainClip;\n"
            + "varying float v_Above;\n"
            + HOUSE_VERTEX
            + "void main() {\n"
            + "  gl_Position = u_Mvp * a_Position;\n"
            + "  v_TexCoord = a_TexCoord;\n"
            + "  vec4 world = u_Model * a_Position;\n"
            + "  v_Depth = dot(world.xyz - u_ViewEye, u_Forward);\n"
            + "  v_MainClip = (u_MainViewProjection * world).xyw;\n"
            + "  v_Above = dot(world.xyz, u_Clip.xyz) - u_Clip.w;\n"
            + HOUSE_POINT
            + "}\n";
    private static final String QUAD_FRAGMENT =
        "#extension GL_OES_EGL_image_external : require\n"
            + "precision mediump float;\n"
            + "varying vec2 v_TexCoord;\n"
            + "uniform sampler2D u_Texture;\n"
            + "uniform float u_Alpha;\n"
            + "uniform float u_Premultiplied;\n"
            + "uniform float u_Additive;\n"
            + "uniform vec3 u_Tint;\n"
            + "uniform sampler2D u_SkyMask;\n"
            + "uniform samplerExternalOES u_SkyCamera;\n"
            + "uniform float u_SkyOnly;\n"
            + "uniform vec4 u_SkyMapX;\n"
            + "uniform vec4 u_SkyMapY;\n"
            + "uniform vec4 u_CamMapX;\n"
            + "uniform vec4 u_CamMapY;\n"
            + "varying float v_Depth;\n"
            + "varying vec3 v_MainClip;\n"
            + "varying float v_Above;\n"
            + "uniform float u_Occlude;\n"
            + "uniform float u_DepthFromMain;\n"
            + "uniform vec4 u_DepthMapX;\n"
            + "uniform vec4 u_DepthMapY;\n"
            + "uniform sampler2D u_Depth;\n"
            + HIDDEN
            + "float skyHere() {\n"
            + "  if (u_SkyOnly < 0.5) return 1.0;\n"
            + "  vec3 v = vec3(gl_FragCoord.x * u_SkyMapX.w, 1.0 - gl_FragCoord.y * u_SkyMapY.w, 1.0);\n"
            + "  vec4 label = texture2D(u_SkyMask, vec2(dot(u_SkyMapX.xyz, v), dot(u_SkyMapY.xyz, v)));\n"
            + "  if (u_CamMapX.w <= 0.0) return label.r;\n"
            + "  vec3 c = texture2D(u_SkyCamera, vec2(dot(u_CamMapX.xyz, v), dot(u_CamMapY.xyz, v))).rgb;\n"
            + "  float y = dot(c, vec3(0.299, 0.587, 0.114));\n"
            + "  float key = max(smoothstep(0.5 * u_CamMapX.w, 0.8 * u_CamMapX.w, y), smoothstep(0.04, 0.12, c.b - c.r));\n"
            + "  return label.a * mix(key, max(key, 0.85), label.r);\n"
            + "}\n"
            + "void main() { if (v_Above < 0.0) discard; float behind = hidden(); if (behind > 0.98) discard;"
            + " vec4 c = texture2D(u_Texture, v_TexCoord); float sky = skyHere() * (1.0 - behind);"
            + " gl_FragColor = vec4(c.rgb * u_Tint * mix(1.0, u_Alpha * sky, u_Premultiplied), c.a * u_Alpha * sky * (1.0 - u_Additive)); }\n";

    // Placed 3D things (flags, banners, arrows): lit from above, both sides shaded
    // alike. With u_Wave above 0 the mesh is a unit cloth blowing from its pole
    // edge (texture u = 0). A flag (u_Calm 0) has a slow swing about the pole, a
    // travelling ripple and a quicker flutter, all growing towards the free end.
    // A banner (u_Calm 1) moves slower, in long waves (less than one along the
    // cloth), and its breeze comes and goes, so its lettering stays readable.
    // A banner also sags a little at its free end when the breeze drops, and its
    // ripples run a little diagonally, as real cloth's do.
    //
    // Inside a wigwam, u_Sun dims the daylight and u_FireLight (the fire's
    // colour, flickering) lights each surface from u_FirePos, falling off with
    // distance and brightest where it faces the fire.
    //
    // With u_Flatten above 0 the same shape is its shadow instead: slid along
    // u_ShadowDir onto the surface through u_Foot facing u_PlaneNormal (the
    // ground under a flag, the wall an arrow is in), faded with distance from
    // u_Foot.
    private static final String MESH_VERTEX =
        "uniform mat4 u_Mvp;\n"
            + "uniform mat4 u_Model;\n"
            + "uniform mat4 u_ViewProjection;\n"
            + "uniform float u_Wave;\n"
            + "uniform float u_Calm;\n"
            + "uniform float u_Time;\n"
            + "uniform float u_Flatten;\n"
            + "uniform vec3 u_Foot;\n"
            + "uniform vec3 u_PlaneNormal;\n"
            + "uniform vec3 u_ShadowDir;\n"
            + "uniform float u_FadeLength;\n"
            + "uniform vec3 u_Eye;\n"
            + "uniform vec3 u_FirePos;\n"
            + "uniform vec3 u_ViewEye;\n"
            + "uniform vec3 u_Forward;\n"
            + "uniform mat4 u_MainViewProjection;\n"
            + "uniform vec4 u_Clip;\n"
            + "uniform float u_NormalLight;\n"
            + "attribute vec3 a_Position;\n"
            + "attribute vec3 a_Normal;\n"
            + "attribute vec2 a_TexCoord;\n"
            + "varying vec2 v_TexCoord;\n"
            + "varying vec3 v_Normal;\n"
            + "varying vec3 v_ToEye;\n"
            + "varying vec3 v_FromFire;\n"
            + "varying vec2 v_Fade;\n"
            + "varying float v_Depth;\n"
            + "varying vec3 v_MainClip;\n"
            + "varying float v_Light;\n"
            + HOUSE_VERTEX
            + "void main() {\n"
            + "  vec3 p = a_Position;\n"
            + "  vec3 n = a_Normal;\n"
            + "  if (u_Wave > 0.0) {\n"
            + "    float along = a_TexCoord.x;\n"
            + "    float bend;\n"
            + "    float slope;\n"
            + "    if (u_Calm > 0.5) {\n"
            + "      float breeze = 0.6 * sin(0.21 * u_Time) + 0.4 * sin(0.53 * u_Time + 1.7);\n"
            + "      float gust = 0.4 + 0.6 * smoothstep(-0.3, 0.8, breeze);\n"
            + "      float swing = 0.45 * sin(0.37 * u_Time);\n"
            + "      float phase = 2.4 * along - 1.15 * u_Time + 1.3 * a_TexCoord.y;\n"
            + "      float flutter = 7.0 * along - 3.1 * u_Time + 2.2 * a_TexCoord.y;\n"
            + "      bend = swing + gust * (sin(phase) + 0.12 * sin(flutter));\n"
            + "      slope = bend + along * gust * (2.4 * cos(phase) + 0.84 * cos(flutter));\n"
            + "      p.y -= 0.07 * (1.0 - 0.6 * gust) * along * along;\n"
            + "    } else {\n"
            + "      float swing = 2.0 * sin(0.8 * u_Time);\n"
            + "      float phase = 5.0 * along - 3.4 * u_Time + 0.9 * a_TexCoord.y;\n"
            + "      float flutter = 11.0 * along - 6.5 * u_Time + 2.0 * a_TexCoord.y;\n"
            + "      bend = swing + sin(phase) + 0.3 * sin(flutter);\n"
            + "      slope = bend + along * (5.0 * cos(phase) + 3.3 * cos(flutter));\n"
            + "    }\n"
            + "    p.z += u_Wave * along * bend;\n"
            + "    n = normalize(vec3(-u_Wave * slope, 0.0, 1.0));\n"
            + "  }\n"
            + "  v_TexCoord = a_TexCoord;\n"
            + "  v_Normal = (u_Model * vec4(n, 0.0)).xyz;\n"
            + "  vec4 world = u_Model * vec4(p, 1.0);\n"
            + "  v_ToEye = u_Eye - world.xyz;\n"
            + "  v_FromFire = world.xyz - u_FirePos;\n"
            + "  v_Fade = vec2(1.0, dot(world.xyz, u_Clip.xyz) - u_Clip.w);\n"
            + "  if (u_Flatten > 0.0) {\n"
            + "    float above = dot(world.xyz - u_Foot, u_PlaneNormal);\n"
            + "    world.xyz -= u_ShadowDir * (above / dot(u_ShadowDir, u_PlaneNormal));\n"
            + "    world.xyz += u_PlaneNormal * 0.003;\n"
            + "    v_Fade.x = 1.0 - clamp(distance(world.xyz, u_Foot) / u_FadeLength, 0.0, 1.0);\n"
            + "    gl_Position = u_ViewProjection * world;\n"
            + "    gl_Position.z = 0.9999 * gl_Position.w;\n"
            + "    if (u_Flatten > 1.5 && gl_Position.w > 0.1) gl_Position = vec4(gl_Position.xy / gl_Position.w, 0.9999, 1.0);\n"
            + "  } else {\n"
            + "    gl_Position = u_Mvp * vec4(p, 1.0);\n"
            + "  }\n"
            + "  v_Depth = dot(world.xyz - u_ViewEye, u_Forward);\n"
            + "  v_MainClip = (u_MainViewProjection * world).xyw;\n"
            + "  v_Light = u_NormalLight > 0.5 ? -length(a_Normal) : 1.0;\n"
            + HOUSE_POINT
            + "}\n";
    // A flag or banner reads the same from both sides: on its back the band
    // u_Mirror describes (centre, and where the mirroring fades out and ends,
    // as half-widths in texture u) is un-mirrored, as on a printed two-sided
    // flag: the flag's seal, a banner's lettering. The rest of the cloth, with
    // its tears and wear or its swallowtail, stays where it is, and the shadow
    // has the same cut-outs. u_Gloss adds a highlight for carbon, metal,
    // plastic and varnish.
    //
    // Real light (u_LightOn, ArActivity.updateLight): ARCore's estimate of the main light (its
    // direction, towards it, and colour) and the light all round (u_SH, spherical harmonics),
    // levelled to their own running average as the camera levels its exposure; softened (the
    // light wraps round a little, more on cloth, and the contrast is eased) so a bright room
    // gives no harsh dark sides (Jeremy, 2026-12-01); else the old light from above. Occlusion (u_Occlude): where the camera's depth (u_Depth, millimetres
    // in two bytes) shows the real world in front of a fragment, it fades out and is cut away
    // (Jeremy, 2026-12-01: an arrow in the next room hidden round the corner).
    private static final String MESH_FRAGMENT =
        "#extension GL_OES_EGL_image_external : require\n"
            + "precision mediump float;\n"
            + "varying vec2 v_TexCoord;\n"
            + "varying vec3 v_Normal;\n"
            + "varying vec3 v_ToEye;\n"
            + "varying vec3 v_FromFire;\n"
            + "varying vec2 v_Fade;\n"
            + "varying float v_Depth;\n"
            + "varying vec3 v_MainClip;\n"
            + "varying float v_Light;\n"
            + "uniform sampler2D u_Texture;\n"
            + "uniform float u_Sun;\n"
            + "uniform float u_LightOn;\n"
            + "uniform vec3 u_LightDir;\n"
            + "uniform vec3 u_LightColor;\n"
            + "uniform vec3 u_LightTint;\n"
            + "uniform vec3 u_SH[9];\n"
            + "uniform sampler2D u_Depth;\n"
            + "uniform float u_Occlude;\n"
            + "uniform float u_DepthFromMain;\n"
            + "uniform vec4 u_DepthMapX;\n"
            + "uniform vec4 u_DepthMapY;\n"
            + "uniform vec3 u_FireLight;\n"
            + "uniform float u_UseTexture;\n"
            + "uniform float u_Paint;\n"
            + "uniform float u_TwoSided;\n"
            + "uniform vec3 u_Mirror;\n"
            + "uniform float u_Gloss;\n"
            + "uniform float u_Shine;\n"
            + "uniform float u_Metal;\n"
            + "uniform float u_Solid;\n"
            + "uniform float u_Ambient;\n"
            + "uniform float u_ShadowAlpha;\n"
            + "uniform float u_SoftShadow;\n"
            + "uniform vec3 u_Strip;\n"
            + "uniform vec4 u_Color;\n"
            + "uniform sampler2D u_SkyMask;\n"
            + "uniform samplerExternalOES u_SkyCamera;\n"
            + "uniform float u_SkyOnly;\n"
            + "uniform vec4 u_SkyMapX;\n"
            + "uniform vec4 u_SkyMapY;\n"
            + "uniform vec4 u_CamMapX;\n"
            + "uniform vec4 u_CamMapY;\n"
            + "float skyHere() {\n"
            + "  if (u_SkyOnly < 0.5) return 1.0;\n"
            + "  vec3 v = vec3(gl_FragCoord.x * u_SkyMapX.w, 1.0 - gl_FragCoord.y * u_SkyMapY.w, 1.0);\n"
            + "  vec4 label = texture2D(u_SkyMask, vec2(dot(u_SkyMapX.xyz, v), dot(u_SkyMapY.xyz, v)));\n"
            + "  if (u_CamMapX.w <= 0.0) return label.r;\n"
            + "  vec3 c = texture2D(u_SkyCamera, vec2(dot(u_CamMapX.xyz, v), dot(u_CamMapY.xyz, v))).rgb;\n"
            + "  float y = dot(c, vec3(0.299, 0.587, 0.114));\n"
            + "  float key = max(smoothstep(0.5 * u_CamMapX.w, 0.8 * u_CamMapX.w, y), smoothstep(0.04, 0.12, c.b - c.r));\n"
            + "  return label.a * mix(key, max(key, 0.85), label.r);\n"
            + "}\n"
            + HIDDEN
            + "void main() {\n"
            + "  if (v_Fade.y < 0.0) discard;\n"
            + "  float behind = hidden();\n"
            + "  if (behind > 0.98) discard;\n"
            + "  vec4 cloth = u_UseTexture > 0.5 ? texture2D(u_Texture, v_TexCoord) : vec4(1.0);\n"
            + "  if (u_Paint > 0.5) cloth = vec4(v_TexCoord, 1.0 - v_TexCoord.x - v_TexCoord.y, 1.0);\n"
            + "  if (u_SoftShadow > 0.5) {\n"
            + "    float d = v_TexCoord.y * u_Strip.x;\n"
            + "    float across = abs(v_TexCoord.x - 0.5) * 2.0 * u_Strip.y;\n"
            + "    float core = u_Strip.z + 0.01 * d;\n"
            + "    float blur = 0.0015 + 0.06 * d;\n"
            + "    float apart = length(vec2(across, max(core - d, 0.0)));\n"
            + "    float strength = (1.0 - v_TexCoord.y) * min(1.0, (core + 0.002) / (core + 0.45 * blur));\n"
            + "    float soft = u_ShadowAlpha * strength * (1.0 - smoothstep(core - blur, core + blur, apart)) * (1.0 - behind);\n"
            + "    if (soft < 0.003) discard;\n"
            + "    gl_FragColor = vec4(0.0, 0.0, 0.0, soft);\n"
            + "    return;\n"
            + "  }\n"
            + "  if (cloth.a < 0.5) discard;\n"
            + "  if (v_Light < 0.0) cloth.rgb /= cloth.a;\n"
            + "  if (u_ShadowAlpha > 0.0) {\n"
            + "    gl_FragColor = vec4(0.0, 0.0, 0.0, u_ShadowAlpha * v_Fade.x * (1.0 - behind));\n"
            + "    return;\n"
            + "  }\n"
            + "  if (u_Solid > 0.5) cloth = vec4(cloth.rgb / cloth.a, 1.0);\n"
            + "  vec3 normal = normalize(v_Normal);\n"
            + "  vec3 sun = u_LightOn > 0.5 ? u_LightDir : normalize(vec3(0.35, 0.9, 0.25));\n"
            + "  vec4 base = u_UseTexture > 0.5 || u_Paint > 0.5 ? cloth * u_Color : u_Color;\n"
            + "  base.rgb *= abs(v_Light);\n"
            + "  if (u_TwoSided > 0.5 && !gl_FrontFacing) {\n"
            + "    vec4 flipped = texture2D(u_Texture, vec2(2.0 * u_Mirror.x - v_TexCoord.x, v_TexCoord.y));\n"
            + "    base = mix(base, flipped, 1.0 - smoothstep(u_Mirror.y, u_Mirror.z, abs(v_TexCoord.x - u_Mirror.x)));\n"
            + "  }\n"
            + "  vec3 colour;\n"
            + "  if (u_LightOn > 0.5) {\n"
            + "    vec3 n = dot(normal, v_ToEye) < 0.0 ? -normal : normal;\n"
            + "    vec3 around = u_SH[0] + u_SH[1] * n.y + u_SH[2] * n.z + u_SH[3] * n.x + u_SH[4] * (n.y * n.x)\n"
            + "      + u_SH[5] * (n.y * n.z) + u_SH[6] * (3.0 * n.z * n.z - 1.0) + u_SH[7] * (n.z * n.x) + u_SH[8] * (n.x * n.x - n.y * n.y);\n"
            + "    float wrap = u_TwoSided > 0.5 ? 0.6 : 0.35;\n"
            + "    float facing = clamp((dot(n, sun) + wrap) / (1.0 + wrap), 0.0, 1.0);\n"
            + "    vec3 shade = max(around, vec3(0.0)) + u_LightColor * facing;\n"
            + "    shade = clamp(0.25 + 0.75 * shade, vec3(0.55 + 0.2 * u_Ambient), vec3(1.4));\n"
            + "    colour = base.rgb * shade * u_Sun;\n"
            + "  } else {\n"
            + "    float light = abs(dot(normal, sun));\n"
            + "    colour = base.rgb * (u_Ambient + (1.0 - u_Ambient) * light) * u_Sun;\n"
            + "  }\n"
            + "  if (u_FireLight.r > 0.0) {\n"
            + "    float far = length(v_FromFire);\n"
            + "    float facing = 0.35 + 0.65 * abs(dot(normal, v_FromFire / max(far, 0.001)));\n"
            + "    colour += base.rgb * u_FireLight * facing / (1.0 + 2.4 * far * far);\n"
            + "  }\n"
            + "  if (u_Gloss > 0.0) {\n"
            + "    vec3 eye = normalize(v_ToEye);\n"
            + "    if (dot(normal, eye) < 0.0) normal = -normal;\n"
            + "    float shine = pow(max(dot(normal, normalize(sun + eye)), 0.0), u_Shine);\n"
            + "    colour += u_Gloss * shine * base.a * mix(vec3(1.0), base.rgb * 1.6, u_Metal) * (u_LightOn > 0.5 ? u_LightTint : vec3(1.0));\n"
            + "  }\n"
            + "  float sky = skyHere();\n"
            + "  if (sky < 0.04) discard;\n"
            + "  gl_FragColor = vec4(colour, base.a * sky * (1.0 - behind));\n"
            + "}\n";

    // The portal's place (ArPortal): a picture on a sphere, unlit, seen only through its doorway
    // from outside, or all round but through the doorway from inside. Worked out in the
    // portal's own frame (the doorway an oval in z = 0 standing on y = 0): where the line from
    // the eye to each point crosses the doorway's plane decides it, so nothing else in the scene
    // is hidden and no stencil is needed. u_Mode: 1 outside, -1 inside. u_Floor: the ground's
    // height in that frame (while the doorway rises out of it, nothing shows below it).
    private static final String PANO_VERTEX =
        "uniform mat4 u_Mvp;\n"
            + "attribute vec3 a_Position;\n"
            + "attribute vec2 a_TexCoord;\n"
            + "varying vec2 v_TexCoord;\n"
            + "varying vec3 v_Local;\n"
            + "void main() {\n"
            + "  gl_Position = u_Mvp * vec4(a_Position, 1.0);\n"
            + "  v_TexCoord = a_TexCoord;\n"
            + "  v_Local = a_Position;\n"
            + "}\n";
    private static final String PANO_FRAGMENT =
        "#ifdef GL_FRAGMENT_PRECISION_HIGH\n"
            + "precision highp float;\n"
            + "#else\n"
            + "precision mediump float;\n"
            + "#endif\n"
            + "varying vec2 v_TexCoord;\n"
            + "varying vec3 v_Local;\n"
            + "uniform sampler2D u_Texture;\n"
            + "uniform vec3 u_Eye;\n"
            + "uniform vec2 u_Door;\n"
            + "uniform float u_Mode;\n"
            + "uniform float u_Floor;\n"
            + "uniform float u_Alpha;\n"
            + "void main() {\n"
            + "  float through = 0.0;\n"
            + "  if ((u_Eye.z > 0.0) != (v_Local.z > 0.0)) {\n"
            + "    vec3 cross = mix(u_Eye, v_Local, u_Eye.z / (u_Eye.z - v_Local.z));\n"
            + "    vec2 o = vec2(cross.x / u_Door.x, (cross.y - u_Door.y) / u_Door.y);\n"
            + "    if (dot(o, o) <= 1.0 && cross.y >= u_Floor) through = 1.0;\n"
            + "  }\n"
            + "  if (u_Mode > 0.0 && (through < 0.5 || v_Local.z > 0.0)) discard;\n"
            + "  if (u_Mode < 0.0 && through > 0.5) discard;\n"
            + "  gl_FragColor = vec4(texture2D(u_Texture, v_TexCoord).rgb, u_Alpha);\n"
            + "}\n";

    /** A placed 3D thing's triangles: interleaved position, normal and texture coordinates. */
    static final class Mesh {
        final FloatBuffer vertices;
        final ShortBuffer indices;
        final int count;

        Mesh(float[] vertexData, short[] indexData) {
            vertices = buffer(vertexData);
            indices = ByteBuffer.allocateDirect(indexData.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
            indices.put(indexData).position(0);
            count = indexData.length;
        }
    }

    private static final float[] NDC_QUAD = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
    // Unit quad in the XY plane facing +Z; texture v grows downwards.
    private static final float[] UNIT_QUAD = {
        -0.5f, -0.5f, 0f, 0f, 1f,
        0.5f, -0.5f, 0f, 1f, 1f,
        -0.5f, 0.5f, 0f, 0f, 0f,
        0.5f, 0.5f, 0f, 1f, 0f,
    };

    int cameraTexture;
    int wideTexture;
    private FloatBuffer wideTexCoords;
    private int backgroundProgram;
    private int wideCopyProgram;
    private int wideShowProgram;
    /**
     * The ultrawide's recent pictures, copied as they come so the camera never waits for the
     * screen: each slot a texture and its framebuffer, upright and whole, up to WIDE_KEPT of them
     * (about 10 MB each on the S25).
     */
    static final int WIDE_KEPT = 8;
    private final int[] wideSlotTexture = new int[WIDE_KEPT];
    private final int[] wideSlotFramebuffer = new int[WIDE_KEPT];
    private int wideSlotWidth;
    private int wideSlotHeight;
    private int quadProgram;
    // The quad program's uniforms and attributes, found once (hundreds of quads a frame in the sky show).
    private int quadMvp;
    private int quadAlpha;
    private int quadPremultiplied;
    private int quadAdditive;
    private int quadTint;
    private int quadModel;
    private int quadOcclude;
    private int quadSlack;
    private int quadClip;
    private int quadPosition;
    private int quadTexCoord;
    private int meshProgram;
    private int panoProgram;
    private FloatBuffer ndcCoords;
    private FloatBuffer cameraTexCoords;
    private FloatBuffer unitQuad;
    private final float[] mvp = new float[16];

    private final Map<String, int[]> textures = new HashMap<>();
    private final ConcurrentLinkedQueue<Object[]> uploads = new ConcurrentLinkedQueue<>();

    void init() {
        int[] ids = new int[1];
        GLES20.glGenTextures(1, ids, 0);
        cameraTexture = ids[0];
        externalTexture(cameraTexture);
        // The ultrawide's picture gets its texture when attached (attachWide).
        wideTexture = 0;

        backgroundProgram = program(BACKGROUND_VERTEX, BACKGROUND_FRAGMENT);
        try {
            wideCopyProgram = program(WIDE_VERTEX, WIDE_COPY_FRAGMENT);
            wideShowProgram = program(WIDE_VERTEX, WIDE_SHOW_FRAGMENT);
        } catch (IllegalStateException error) {
            // A GPU that rejects them loses only .6 (it goes back to 1×), not AR.
            android.util.Log.w("OnThisSiteAR", "AR wide: shaders unavailable: " + error.getMessage());
            wideCopyProgram = 0;
            wideShowProgram = 0;
        }
        // The copies went with the old GL context.
        java.util.Arrays.fill(wideSlotTexture, 0);
        java.util.Arrays.fill(wideSlotFramebuffer, 0);
        wideSlotWidth = 0;
        wideSlotHeight = 0;
        quadProgram = program(QUAD_VERTEX, QUAD_FRAGMENT);
        quadMvp = GLES20.glGetUniformLocation(quadProgram, "u_Mvp");
        quadAlpha = GLES20.glGetUniformLocation(quadProgram, "u_Alpha");
        quadPremultiplied = GLES20.glGetUniformLocation(quadProgram, "u_Premultiplied");
        quadAdditive = GLES20.glGetUniformLocation(quadProgram, "u_Additive");
        quadTint = GLES20.glGetUniformLocation(quadProgram, "u_Tint");
        quadModel = GLES20.glGetUniformLocation(quadProgram, "u_Model");
        quadOcclude = GLES20.glGetUniformLocation(quadProgram, "u_Occlude");
        quadSlack = GLES20.glGetUniformLocation(quadProgram, "u_Slack");
        quadClip = GLES20.glGetUniformLocation(quadProgram, "u_Clip");
        quadPosition = GLES20.glGetAttribLocation(quadProgram, "a_Position");
        quadTexCoord = GLES20.glGetAttribLocation(quadProgram, "a_TexCoord");
        try {
            meshProgram = program(MESH_VERTEX, MESH_FRAGMENT);
        } catch (IllegalStateException error) {
            // A GPU that rejects it loses only the 3D things, not AR.
            android.util.Log.w("OnThisSiteAR", "3D shader unavailable: " + error.getMessage());
            meshProgram = 0;
        }
        try {
            panoProgram = program(PANO_VERTEX, PANO_FRAGMENT);
        } catch (IllegalStateException error) {
            android.util.Log.w("OnThisSiteAR", "Portal shader unavailable: " + error.getMessage());
            panoProgram = 0;
        }
        for (int program : new int[] {quadProgram, meshProgram}) {
            if (program == 0) continue;
            GLES20.glUseProgram(program);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "u_Texture"), 0);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "u_SkyMask"), 1);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "u_SkyCamera"), 2);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "u_Depth"), 3);
        }
        GLES20.glUseProgram(0);
        ndcCoords = buffer(NDC_QUAD);
        cameraTexCoords = buffer(new float[8]);
        wideTexCoords = buffer(new float[8]);
        unitQuad = buffer(UNIT_QUAD);
        // Textures from a previous GL context are gone; re-upload on demand.
        textures.clear();
        depthTexture = 0;
        depthWidth = 0;
        depthHeight = 0;
    }

    void drawBackground(Frame frame) {
        syncBackground(frame);
        if (frame.getTimestamp() == 0) return;
        drawCamera(cameraTexture, cameraTexCoords);
    }

    /** Keeps ARCore's picture lined up with the view (after a turn of the screen) without drawing it. */
    void syncBackground(Frame frame) {
        if (frame.hasDisplayGeometryChanged()) {
            ndcCoords.position(0);
            cameraTexCoords.position(0);
            frame.transformCoordinates2d(
                Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, ndcCoords,
                Coordinates2d.TEXTURE_NORMALIZED, cameraTexCoords);
        }
    }

    /**
     * The ultrawide's picture (ArSharedCamera.feed) on a new texture of this GL context. The
     * name must be unused, so a fresh one: detaching an earlier picture deleted its texture.
     */
    void attachWide(android.graphics.SurfaceTexture feed) {
        int[] ids = new int[1];
        GLES20.glGenTextures(1, ids, 0);
        wideTexture = ids[0];
        feed.attachToGLContext(wideTexture);
        externalTexture(wideTexture);
    }

    /**
     * The ultrawide's latched picture, copied whole and upright (width by height) into slot:
     * texMatrix is its SurfaceTexture transform. Leaves the screen's framebuffer and viewport
     * bound. False when the GPU can't make the copy.
     */
    boolean copyWide(int slot, float[] texMatrix, int width, int height, int viewportWidth, int viewportHeight) {
        if (wideTexture == 0 || wideCopyProgram == 0 || wideShowProgram == 0 || width <= 0 || height <= 0) return false;
        if (width != wideSlotWidth || height != wideSlotHeight) {
            freeWideSlots();
            wideSlotWidth = width;
            wideSlotHeight = height;
        }
        if (wideSlotTexture[slot] == 0) {
            // On unit 0, as every picture here is drawn from (the sky mask and depth keep theirs).
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            int[] ids = new int[1];
            GLES20.glGenTextures(1, ids, 0);
            int texture = ids[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glGenFramebuffers(1, ids, 0);
            int framebuffer = ids[0];
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, framebuffer);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texture, 0);
            int status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                GLES20.glDeleteFramebuffers(1, new int[] {framebuffer}, 0);
                GLES20.glDeleteTextures(1, new int[] {texture}, 0);
                android.util.Log.w("OnThisSiteAR", "AR wide: no copy of the ultrawide's picture (framebuffer " + status + ")");
                return false;
            }
            wideSlotTexture[slot] = texture;
            wideSlotFramebuffer[slot] = framebuffer;
        }
        // The copy's corners (bottom left, bottom right, top left, top right) on the camera's texture.
        float[] corner = new float[4];
        float[] out = new float[4];
        float[] coords = new float[8];
        for (int i = 0; i < 4; i++) {
            corner[0] = (i & 1) == 0 ? 0f : 1f;
            corner[1] = i < 2 ? 0f : 1f;
            corner[2] = 0f;
            corner[3] = 1f;
            android.opengl.Matrix.multiplyMV(out, 0, texMatrix, 0, corner, 0);
            coords[i * 2] = out[0];
            coords[i * 2 + 1] = out[1];
        }
        wideTexCoords.position(0);
        wideTexCoords.put(coords);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, wideSlotFramebuffer[slot]);
        GLES20.glViewport(0, 0, width, height);
        GLES20.glDisable(GLES20.GL_BLEND);
        drawFullView(wideCopyProgram, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, wideTexture, wideTexCoords);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight);
        return true;
    }

    /**
     * A copied ultrawide picture (copyWide) over the whole view: texture coordinates for the
     * view's corners (bottom left, bottom right, top left, top right), each u then v, on the copy.
     */
    void drawWideBackground(int slot, float[] corners) {
        if (slot < 0 || slot >= WIDE_KEPT || wideSlotTexture[slot] == 0) return;
        wideTexCoords.position(0);
        wideTexCoords.put(corners);
        drawFullView(wideShowProgram, GLES20.GL_TEXTURE_2D, wideSlotTexture[slot], wideTexCoords);
    }

    /** Lets go of the ultrawide's copies (about 10 MB each), as at 1×. */
    void freeWideSlots() {
        for (int i = 0; i < WIDE_KEPT; i++) {
            if (wideSlotFramebuffer[i] != 0) GLES20.glDeleteFramebuffers(1, new int[] {wideSlotFramebuffer[i]}, 0);
            if (wideSlotTexture[i] != 0) GLES20.glDeleteTextures(1, new int[] {wideSlotTexture[i]}, 0);
            wideSlotFramebuffer[i] = 0;
            wideSlotTexture[i] = 0;
        }
        wideSlotWidth = 0;
        wideSlotHeight = 0;
    }

    boolean hasWideSlots() {
        return wideSlotWidth != 0;
    }

    private static void externalTexture(int texture) {
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
    }

    private void drawCamera(int texture, FloatBuffer texCoords) {
        drawFullView(backgroundProgram, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture, texCoords);
    }

    /** A texture over the whole view (or framebuffer), with no depth: the camera's pictures. */
    private void drawFullView(int program, int target, int texture, FloatBuffer texCoords) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(false);
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(target, texture);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "u_Texture"), 0);
        int position = GLES20.glGetAttribLocation(program, "a_Position");
        int texCoord = GLES20.glGetAttribLocation(program, "a_TexCoord");
        ndcCoords.position(0);
        texCoords.position(0);
        GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, ndcCoords);
        GLES20.glVertexAttribPointer(texCoord, 2, GLES20.GL_FLOAT, false, 0, texCoords);
        GLES20.glEnableVertexAttribArray(position);
        GLES20.glEnableVertexAttribArray(texCoord);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(position);
        GLES20.glDisableVertexAttribArray(texCoord);
        GLES20.glDepthMask(true);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }

    void beginQuads() {
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        // Transparent quads are drawn back to front without depth writes so
        // a photo behind a card never punches holes in it.
        GLES20.glDepthMask(false);
        GLES20.glUseProgram(quadProgram);
        // The depth for any quad that asks (drawQuad's occlude); none hidden unless it asks.
        bindDepth(quadProgram, true);
        GLES20.glUniform1f(quadOcclude, 0f);
    }

    void endQuads() {
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    /** model already includes the quad's world pose and its width/height scale. */
    void drawQuad(float[] viewProjection, float[] model, int texture, float alpha) {
        drawQuad(viewProjection, model, texture, alpha, false);
    }

    /**
     * premultiplied: blend the texture as Android drew it (colour already
     * multiplied by alpha), so a soft coloured glow lights what is behind it
     * instead of darkening it. Placed artwork (the neon stickers) needs this.
     */
    void drawQuad(float[] viewProjection, float[] model, int texture, float alpha, boolean premultiplied) {
        drawQuad(viewProjection, model, texture, alpha, premultiplied, 0f);
    }

    /** additive (0 to 1): how far it adds its light to what is behind instead of covering it, as fire glows. */
    void drawQuad(float[] viewProjection, float[] model, int texture, float alpha, boolean premultiplied, float additive) {
        drawQuad(viewProjection, model, texture, alpha, premultiplied, additive, false);
    }

    /** skyOnly: shown only where the camera sees sky (setSkyMask), so trees and buildings stand in front of it. */
    void drawQuad(float[] viewProjection, float[] model, int texture, float alpha, boolean premultiplied, float additive, boolean skyOnly) {
        drawQuad(viewProjection, model, texture, alpha, premultiplied, additive, skyOnly, null);
    }

    /** tint: the texture's colour multiplied by it (null: as drawn). */
    void drawQuad(float[] viewProjection, float[] model, int texture, float alpha, boolean premultiplied, float additive, boolean skyOnly,
                  float[] tint) {
        drawQuad(viewProjection, model, texture, alpha, premultiplied, additive, skyOnly, tint, 0f, null, null);
    }

    /**
     * occlude: above 0, hidden where the real world stands in front of it (setOcclusion), as the
     * 3D things are, with that much more slack than they have (STICKER_SLACK for a sticker on its
     * surface). clip: a world plane (normal, offset) below which nothing is drawn (null: none),
     * as a piece rising out of the ground is cut off at it. house: the house it is in
     * (ArWigwam.house), where nothing real hides it (null: none).
     */
    void drawQuad(float[] viewProjection, float[] model, int texture, float alpha, boolean premultiplied, float additive, boolean skyOnly,
                  float[] tint, float occlude, float[] clip, float[] house) {
        if (texture == 0 || alpha <= 0.01f) return;
        GLES20.glUniformMatrix4fv(quadModel, 1, false, model, 0);
        GLES20.glUniform1f(quadOcclude, occlude > 0f && occludeOn ? 1f : 0f);
        GLES20.glUniform1f(quadSlack, occlude);
        if (occlude > 0f && occludeOn) bindHouse(quadProgram, house);
        GLES20.glUniform4fv(quadClip, 1, clip != null ? clip : NO_CLIP, 0);
        bindSky(quadProgram, skyOnly);
        GLES20.glBlendFunc(premultiplied ? GLES20.GL_ONE : GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, model, 0);
        GLES20.glUniformMatrix4fv(quadMvp, 1, false, mvp, 0);
        GLES20.glUniform1f(quadAlpha, Math.min(1f, alpha));
        GLES20.glUniform1f(quadPremultiplied, premultiplied ? 1f : 0f);
        GLES20.glUniform1f(quadAdditive, additive);
        if (tint != null) {
            GLES20.glUniform3f(quadTint, tint[0], tint[1], tint[2]);
        } else {
            GLES20.glUniform3f(quadTint, 1f, 1f, 1f);
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
        int position = quadPosition;
        int texCoord = quadTexCoord;
        unitQuad.position(0);
        GLES20.glVertexAttribPointer(position, 3, GLES20.GL_FLOAT, false, 20, unitQuad);
        unitQuad.position(3);
        GLES20.glVertexAttribPointer(texCoord, 2, GLES20.GL_FLOAT, false, 20, unitQuad);
        GLES20.glEnableVertexAttribArray(position);
        GLES20.glEnableVertexAttribArray(texCoord);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(position);
        GLES20.glDisableVertexAttribArray(texCoord);
    }

    /**
     * Solid 3D things are drawn before the quads, writing depth, so a bubble
     * behind the flag is hidden by it and one in front still shows.
     */
    void beginMeshes() {
        if (meshProgram == 0) return;
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(true);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUseProgram(meshProgram);
    }

    void endMeshes() {
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    /**
     * One placed 3D part to draw this frame: its mesh and pose, its texture
     * (null draws in the colour; with a texture the colour tints it), and how
     * it moves, shines and casts its shadow.
     */
    static final class MeshDraw {
        Mesh mesh;
        float[] model;
        String texture;
        float[] color = {1f, 1f, 1f, 1f};
        // Above 0 the mesh is a unit cloth waving this far (metres) at its free end.
        float wave;
        // A banner's slow wave rather than a flag's.
        boolean calm;
        // The band of a two-sided cloth un-mirrored on its back: centre, fade start, end.
        float[] mirror = {0.5f, 0.285f, 0.33f};
        float gloss;
        // How tight the highlight is (higher is glossier), and whether it takes
        // the surface's own colour, as on metal (0 to 1).
        float shine = 28f;
        float metal;
        // How lit a side facing away from the light still is (0 to 1). A banner is
        // brighter than the flag, so its colour reads true and its words stand out.
        float ambient = 0.5f;
        // How much daylight reaches it (1 outside; less inside a wigwam), and
        // the fire lighting it (world position; null for none).
        float sun = 1f;
        float[] fire;
        // That light is no fire but the found wigwam's orb (ArRewardWigwam): this colour, without a flicker. Null: a fire's.
        float[] glow;
        // How many of the mesh's corners are drawn (0: all of them).
        int corners;
        // Where its shadow falls: a point on the surface it stands on or is stuck
        // into (world x, y, z), that surface's normal, the direction the shadow
        // is cast along, and how far it fades out. A null foot casts none.
        float[] shadowFoot;
        float[] shadowNormal = {0f, 1f, 0f};
        float[] shadowDirection = SUN;
        float shadowFade;
        float shadowAlpha = 0.42f;
        // A soft shadow is drawn only as a shadow (shadowOnly): a strip already lying
        // on its surface (SHADOW_STRIP), shaded exactly in the shader from strip (its
        // length, half its width and the shaft's radius, in metres), and it leaves the
        // depth alone so overlapping soft shadows blend.
        boolean shadowOnly;
        boolean softShadow;
        float[] strip;
        // A cloth that isn't waved by the shader (the LANDBACK flags) but is still double-sided:
        // its back takes the picture turned round (mirror).
        boolean twoSided;
        // Shown only where the camera sees sky (the archer's ships): cut away where a tree,
        // building or person stands in front of the sky (ArGl.setSkyMask), and never by the
        // camera's depth, which can't reach that far (bindDepth).
        boolean skyOnly;
        // Drawn on a face it is (nearly) flush with, a picture on a sign: pulled a few
        // depth steps towards the eye, so from far off the two can't flicker through
        // each other in stripes (z-fighting) however small the gap between them.
        boolean decal;
        // A native plant's mesh (ArPlantShapes): how light each part is, the length of its normal; its
        // sheet's colours are taken back out of their multiplying by alpha (GLUtils uploads them so).
        boolean lightInNormal;
        // An animal's mesh (ArAnimalShape): no picture, each point carries its own colour. How much of it is red and green
        // stands where a picture's coordinates do (the rest is blue), and how bright it is in the length of its normal
        // (so lightInNormal too).
        boolean painted;
        // Cut off below this world plane (normal x, y, z, offset; kept where dot(p, n) >= offset):
        // a piece rising out of the ground (ArEmerge) shows only above it. Null: never cut.
        float[] clip;
        // The house it is part of (ArWigwam.house): nothing real standing where the house stands
        // hides it. Null: none.
        float[] house;
        // How much slack it has against the camera's depth (1; STICKER_SLACK for one lying flat on its surface).
        float slack = 1f;

        static MeshDraw solid(Mesh mesh, float[] model, float[] color) {
            MeshDraw draw = new MeshDraw();
            draw.mesh = mesh;
            draw.model = model;
            draw.color = color;
            return draw;
        }

        static MeshDraw textured(Mesh mesh, float[] model, String texture) {
            MeshDraw draw = new MeshDraw();
            draw.mesh = mesh;
            draw.model = model;
            draw.texture = texture;
            return draw;
        }

        static MeshDraw cloth(Mesh mesh, float[] model, String texture, float wave) {
            MeshDraw draw = textured(mesh, model, texture);
            draw.wave = wave;
            return draw;
        }

        /** Casts its shadow onto the surface through foot facing normal, along direction, fading out by fade metres. */
        MeshDraw shadow(float[] foot, float[] normal, float[] direction, float fade, float alpha) {
            shadowFoot = foot;
            shadowNormal = normal;
            shadowDirection = direction;
            shadowFade = fade;
            shadowAlpha = alpha;
            return this;
        }
    }

    private static final float[] NO_FIRE = {0f, 0f, 0f};
    // The colour of a fire's light.
    private static final float[] FIRE = {1f, 0.56f, 0.24f};
    // A clip plane that keeps everything (dot(p, 0) - (-1) = 1, never below).
    static final float[] NO_CLIP = {0f, 0f, 0f, -1f};
    // How much more slack (ArGl.HIDDEN's margin, times this) a sticker lying on its surface has.
    static final float STICKER_SLACK = 3f;

    /** How bright a fire is at this moment: a steady glow with a quick, uneven flicker. */
    static float fireStrength(float time) {
        return 1.15f + 0.12f * (float) Math.sin(time * 13.1f) + 0.08f * (float) Math.sin(time * 7.3f + 1f) + 0.06f * (float) Math.sin(time * 23.7f + 2f);
    }

    /** The light, from above, that shades every placed thing and casts the flag's shadow (world space). */
    static final float[] SUN = normalize3(0.35f, 0.9f, 0.25f);

    private static float[] normalize3(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[] {x / length, y / length, z / length};
    }

    /** eye is the camera's position (world), for highlights. */
    void drawMesh(float[] viewProjection, MeshDraw draw, int texture, float time, float[] eye) {
        if (ArExport.on) ArExport.draw(draw, time);
        bindSky(meshProgram, draw.skyOnly);
        if (meshProgram == 0 || draw.shadowOnly) return;
        bindDepth(meshProgram, !draw.skyOnly);
        if (draw.slack != 1f) GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Slack"), draw.slack);
        bindHouse(meshProgram, draw.house);
        bindLight(meshProgram);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_SoftShadow"), 0f);
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, draw.model, 0);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(meshProgram, "u_Mvp"), 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(meshProgram, "u_Model"), 1, false, draw.model, 0);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Wave"), draw.wave);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Calm"), draw.calm ? 1f : 0f);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Time"), time);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(meshProgram, "u_Eye"), 1, eye, 0);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_UseTexture"), texture != 0 ? 1f : 0f);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_TwoSided"), draw.wave > 0f || draw.twoSided ? 1f : 0f);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(meshProgram, "u_Mirror"), 1, draw.mirror, 0);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Gloss"), draw.gloss);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Ambient"), draw.ambient);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Sun"), draw.sun);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(meshProgram, "u_FirePos"), 1, draw.fire != null ? draw.fire : NO_FIRE, 0);
        float[] flame = draw.glow != null ? draw.glow : FIRE;
        float strong = draw.fire == null ? 0f : draw.glow != null ? 1f + 0.07f * (float) Math.sin(time * 1.9f) : fireStrength(time);
        GLES20.glUniform3f(GLES20.glGetUniformLocation(meshProgram, "u_FireLight"), flame[0] * strong, flame[1] * strong, flame[2] * strong);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Shine"), draw.shine);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Metal"), draw.metal);
        // Seen from inside its house, a cut-out's soft edges are drawn solid: they let the room's pale ceiling through, a bright
        // line round every stalk of grass at the smoke hole against the evening sky drawn there after them.
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Solid"), draw.house != null && within(draw.house, eye) ? 1f : 0f);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(meshProgram, "u_Color"), 1, draw.color, 0);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Flatten"), 0f);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_ShadowAlpha"), 0f);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(meshProgram, "u_Clip"), 1, draw.clip != null ? draw.clip : NO_CLIP, 0);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_NormalLight"), draw.lightInNormal ? 1f : 0f);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Paint"), draw.painted ? 1f : 0f);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(meshProgram, "u_Texture"), 0);
        if (draw.decal) {
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL);
            GLES20.glPolygonOffset(-2f, -8f);
        }
        drawElements(draw.mesh, draw.corners > 0 ? draw.corners : draw.mesh.count);
        if (draw.decal) GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL);
    }

    /**
     * The mesh's shadow on its surface: the shape slid along the shadow's
     * direction onto the surface, darkest at the foot and fading out by its
     * fade length. Call before the meshes themselves. Every shadow fragment
     * gets the same far depth, so where shadows overlap (the pole's and the
     * cloth's, or a fold of the cloth) the first one wins instead of the two
     * darkening each other, and the real meshes still draw over them.
     */
    void drawShadow(float[] viewProjection, MeshDraw draw, int texture, float time) {
        if (meshProgram == 0 || draw.shadowFoot == null) return;
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, draw.model, 0);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(meshProgram, "u_Mvp"), 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(meshProgram, "u_Model"), 1, false, draw.model, 0);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(meshProgram, "u_ViewProjection"), 1, false, viewProjection, 0);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Wave"), draw.wave);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Calm"), draw.calm ? 1f : 0f);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Time"), time);
        // An animal's body lies over itself many times in its shadow: the same depth everywhere, to the last digit (small, and
        // always in front of the eye, so it may be worked out at its corners), or a GPU that keeps its depth in full precision
        // draws the shadow speckled.
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Flatten"), draw.painted ? 2f : 1f);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(meshProgram, "u_Clip"), 1, draw.clip != null ? draw.clip : NO_CLIP, 0);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_NormalLight"), 0f);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Paint"), 0f);
        bindSky(meshProgram, false);
        bindDepth(meshProgram, true);
        // Lying on its surface like a sticker, and as easily cut up by that surface's own noise.
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_Slack"), STICKER_SLACK);
        bindHouse(meshProgram, draw.house);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(meshProgram, "u_Foot"), 1, draw.shadowFoot, 0);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(meshProgram, "u_PlaneNormal"), 1, draw.shadowNormal, 0);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(meshProgram, "u_ShadowDir"), 1, draw.shadowDirection, 0);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_FadeLength"), draw.shadowFade);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_ShadowAlpha"), draw.shadowAlpha);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_SoftShadow"), draw.softShadow ? 1f : 0f);
        if (draw.strip != null) GLES20.glUniform3fv(GLES20.glGetUniformLocation(meshProgram, "u_Strip"), 1, draw.strip, 0);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProgram, "u_UseTexture"), texture != 0 ? 1f : 0f);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(meshProgram, "u_Texture"), 0);
        if (draw.softShadow) GLES20.glDepthMask(false);
        drawElements(draw.mesh);
        if (draw.softShadow) GLES20.glDepthMask(true);
    }

    /** A strip lying flat (facing +Z), x from -0.5 to 0.5 across and y from 0 to 1 along, texture u across and v along. */
    static final Mesh SHADOW_STRIP = new Mesh(new float[] {
        -0.5f, 0f, 0f, 0f, 0f, 1f, 0f, 0f,
        0.5f, 0f, 0f, 0f, 0f, 1f, 1f, 0f,
        -0.5f, 1f, 0f, 0f, 0f, 1f, 0f, 1f,
        0.5f, 1f, 0f, 0f, 0f, 1f, 1f, 1f,
    }, new short[] {0, 1, 2, 2, 1, 3});

    /** Whether the portal's place can be drawn (its shader built). */
    boolean canDrawPortal() {
        return panoProgram != 0;
    }

    /**
     * The portal's place: a picture on its sphere (in the portal's frame, model), as it is
     * (unlit), shown through the doorway (half sizes door[0] across, door[1] up, its foot at the
     * frame's origin) from outside, or all round but through it from inside; eye in that frame.
     */
    void drawPano(float[] viewProjection, Mesh mesh, float[] model, int texture, float[] eye, float[] door, boolean inside, float floor) {
        if (panoProgram == 0 || texture == 0) return;
        GLES20.glUseProgram(panoProgram);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, model, 0);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(panoProgram, "u_Mvp"), 1, false, mvp, 0);
        GLES20.glUniform3f(GLES20.glGetUniformLocation(panoProgram, "u_Eye"), eye[0], eye[1], eye[2]);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(panoProgram, "u_Door"), door[0], door[1]);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(panoProgram, "u_Mode"), inside ? -1f : 1f);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(panoProgram, "u_Floor"), floor);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(panoProgram, "u_Alpha"), 1f);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(panoProgram, "u_Texture"), 0);
        int position = GLES20.glGetAttribLocation(panoProgram, "a_Position");
        int texCoord = GLES20.glGetAttribLocation(panoProgram, "a_TexCoord");
        mesh.vertices.position(0);
        GLES20.glVertexAttribPointer(position, 3, GLES20.GL_FLOAT, false, 32, mesh.vertices);
        mesh.vertices.position(6);
        GLES20.glVertexAttribPointer(texCoord, 2, GLES20.GL_FLOAT, false, 32, mesh.vertices);
        GLES20.glEnableVertexAttribArray(position);
        GLES20.glEnableVertexAttribArray(texCoord);
        mesh.indices.position(0);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, mesh.count, GLES20.GL_UNSIGNED_SHORT, mesh.indices);
        GLES20.glDisableVertexAttribArray(position);
        GLES20.glDisableVertexAttribArray(texCoord);
    }

    private void drawElements(Mesh mesh) {
        drawElements(mesh, mesh.count);
    }

    private void drawElements(Mesh mesh, int corners) {
        int position = GLES20.glGetAttribLocation(meshProgram, "a_Position");
        int normal = GLES20.glGetAttribLocation(meshProgram, "a_Normal");
        int texCoord = GLES20.glGetAttribLocation(meshProgram, "a_TexCoord");
        mesh.vertices.position(0);
        GLES20.glVertexAttribPointer(position, 3, GLES20.GL_FLOAT, false, 32, mesh.vertices);
        mesh.vertices.position(3);
        GLES20.glVertexAttribPointer(normal, 3, GLES20.GL_FLOAT, false, 32, mesh.vertices);
        mesh.vertices.position(6);
        GLES20.glVertexAttribPointer(texCoord, 2, GLES20.GL_FLOAT, false, 32, mesh.vertices);
        GLES20.glEnableVertexAttribArray(position);
        GLES20.glEnableVertexAttribArray(normal);
        GLES20.glEnableVertexAttribArray(texCoord);
        mesh.indices.position(0);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, corners, GLES20.GL_UNSIGNED_SHORT, mesh.indices);
        GLES20.glDisableVertexAttribArray(position);
        GLES20.glDisableVertexAttribArray(normal);
        GLES20.glDisableVertexAttribArray(texCoord);
    }

    /** Thread-safe: queue a bitmap; it is uploaded at the next frame. */
    void queueTexture(String key, Bitmap bitmap) {
        queueTexture(key, bitmap, false);
    }

    /** repeat: the texture tiles (its sides must be powers of two). */
    void queueTexture(String key, Bitmap bitmap, boolean repeat) {
        ArExport.texture(key, bitmap);
        uploads.add(new Object[] {key, bitmap, repeat});
    }

    /** A texture with its smaller copies made beforehand (each half the last, down to 1 x 1), not by the GPU. */
    void queueTexture(String key, Bitmap[] levels, boolean repeat) {
        ArExport.texture(key, levels[0]);
        uploads.add(new Object[] {key, levels, repeat});
    }

    void processUploads() {
        Object[] upload;
        while ((upload = uploads.poll()) != null) {
            String key = (String) upload[0];
            Bitmap[] levels = upload[1] instanceof Bitmap[] ? (Bitmap[]) upload[1] : null;
            Bitmap bitmap = levels != null ? levels[0] : (Bitmap) upload[1];
            long started = System.nanoTime();
            int wrap = (Boolean) upload[2] ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE;
            int[] existing = textures.remove(key);
            if (existing != null) GLES20.glDeleteTextures(1, existing, 0);
            int[] ids = new int[1];
            GLES20.glGenTextures(1, ids, 0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap);
            if (levels != null) {
                for (int level = 0; level < levels.length; level++) GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, level, levels[level], 0);
            } else {
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0);
                GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
            }
            textures.put(key, new int[] {ids[0], bitmap.getWidth(), bitmap.getHeight()});
            long took = System.nanoTime() - started;
            if (took > 30_000_000L) {
                android.util.Log.i("OnThisSiteAR", String.format(java.util.Locale.US, "AR slow upload: %s, %dx%d, %.0f ms",
                    key, bitmap.getWidth(), bitmap.getHeight(), took / 1e6));
            }
        }
    }

    /**
     * GL thread only: a picture that changes every frame (an animation drawn on a
     * Canvas): its pixels are written into the same texture each time, with no
     * mipmaps (it is seen about life size), so nothing is reallocated.
     */
    // The sky mask: ARCore's scene labels as two channels (luminance: sky; alpha: sky or trees,
    // where the camera's own picture may decide), and how a point on the screen maps into it:
    // mask x and y from the view's (0 to 1, from the top left) as rows (a, b, c) of
    // x * a + y * b + c, and the view's size. With a camera map and the sky's brightness, among
    // the trees the camera's pixels decide: bright or blue (sky between the twigs) shows the
    // ship, dark (a branch) hides it. No texture: everything shows.
    // ---- Real light and occlusion ----

    // ARCore's light estimate, levelled (setRealLight), and the shadows' light following it.
    private boolean lightOn;
    private final float[] lightDir = {0f, 1f, 0f};
    private final float[] lightColor = new float[3];
    private final float[] lightTint = new float[3];
    private final float[] harmonics = new float[27];
    private float lightLevel = -1f;
    // ARCore's spherical harmonics into irradiance (as in its Environmental HDR sample).
    private static final float[] SH_FACTORS = {0.282095f, -0.325735f, 0.325735f, -0.325735f, 0.273137f, -0.273137f, 0.078848f, -0.273137f, 0.136569f};

    /**
     * ARCore's Environmental HDR estimate this frame (direction: towards the main light,
     * world; intensity: its colour; sh: 27 spherical harmonics), or null for none. Levelled to
     * its own running average, as the camera levels its exposure, so things stay as bright as
     * the picture round them while the light's direction, colour and fall across them are
     * real. The ground shadows' light (SUN) eases towards it, never lower than 35 degrees.
     */
    void setRealLight(float[] direction, float[] intensity, float[] sh) {
        if (direction == null || intensity == null || sh == null || sh.length < 27) {
            lightOn = false;
            return;
        }
        float level = luma(sh[0] * SH_FACTORS[0], sh[1] * SH_FACTORS[0], sh[2] * SH_FACTORS[0])
            + 0.5f * luma(intensity[0], intensity[1], intensity[2]);
        if (!(level > 1e-5f)) {
            lightOn = false;
            return;
        }
        lightLevel = lightLevel < 0f ? level : lightLevel + (level - lightLevel) * 0.02f;
        float scale = 1f / lightLevel;
        float[] toward = normalize3(direction[0], direction[1], direction[2]);
        System.arraycopy(toward, 0, lightDir, 0, 3);
        float strongest = Math.max(1e-5f, Math.max(intensity[0], Math.max(intensity[1], intensity[2])));
        for (int i = 0; i < 3; i++) {
            lightColor[i] = intensity[i] * scale;
            lightTint[i] = intensity[i] / strongest;
        }
        for (int i = 0; i < 27; i++) harmonics[i] = sh[i] * SH_FACTORS[i / 3] * scale;
        lightOn = true;
        // The shadows: cast from where the light is, eased, kept steep enough to fall short.
        float across = (float) Math.sqrt(toward[0] * toward[0] + toward[2] * toward[2]);
        float[] target = toward[1] >= 0.574f || across < 1e-4f ? toward
            : new float[] {toward[0] / across * 0.819f, 0.574f, toward[2] / across * 0.819f};
        if (target[1] < 0.574f) target = new float[] {0f, 1f, 0f};
        float[] eased = normalize3(SUN[0] + (target[0] - SUN[0]) * 0.02f, SUN[1] + (target[1] - SUN[1]) * 0.02f,
            SUN[2] + (target[2] - SUN[2]) * 0.02f);
        System.arraycopy(eased, 0, SUN, 0, 3);
    }

    private static float luma(float r, float g, float b) {
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }

    private void bindLight(int program) {
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_LightOn"), lightOn ? 1f : 0f);
        if (!lightOn) return;
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(program, "u_LightDir"), 1, lightDir, 0);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(program, "u_LightColor"), 1, lightColor, 0);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(program, "u_LightTint"), 1, lightTint, 0);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(program, "u_SH"), 9, harmonics, 0);
    }

    // The camera's depth (millimetres, two bytes a pixel), the view's map into it, and the eye
    // and the way it looks (world).
    private int depthTexture;
    private int depthWidth;
    private int depthHeight;
    private boolean occludeOn;
    private final float[] depthMapX = new float[4];
    private final float[] depthMapY = new float[4];
    private final float[] occlusionEye = new float[3];
    // At .6 the screen is the ultrawide's view, the depth the main lens's: each fragment is found
    // in the depth by the main lens's view of it (this view-projection), not by its place on the screen.
    private boolean depthFromMain;
    private final float[] depthMainViewProjection = new float[16];
    private final float[] occlusionForward = {0f, 0f, -1f};

    /** This frame's depth image from ARCore (bytes: little-endian millimetres, width by height, packed). */
    void uploadDepth(ByteBuffer bytes, int width, int height) {
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 2);
        if (depthTexture == 0 || width != depthWidth || height != depthHeight) {
            if (depthTexture == 0) {
                int[] ids = new int[1];
                GLES20.glGenTextures(1, ids, 0);
                depthTexture = ids[0];
            }
            depthWidth = width;
            depthHeight = height;
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, depthTexture);
            // Nearest: the two bytes of a depth can't be blended with a neighbour's.
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE_ALPHA, width, height, 0, GLES20.GL_LUMINANCE_ALPHA,
                GLES20.GL_UNSIGNED_BYTE, bytes);
        } else {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, depthTexture);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, width, height, GLES20.GL_LUMINANCE_ALPHA, GLES20.GL_UNSIGNED_BYTE, bytes);
        }
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4);
    }

    /**
     * Occlusion on (map: the view-to-depth rows ax, bx, cx, ay, by, cy; eye and forward: the
     * camera, world; the view's size in pixels) for the meshes drawn next, or off. mainView: the
     * main lens's view-projection the depth was taken with, each thing found in the depth by it
     * (at .6, in videos, and when the depth is older than the screen's picture); null: by the
     * fragment's place on the screen, which is then the depth's own view.
     */
    void setOcclusion(boolean on, float[] map, float[] eye, float[] forward, int viewWidth, int viewHeight, float[] mainView) {
        occludeOn = on && depthTexture != 0;
        if (!occludeOn) return;
        depthFromMain = mainView != null;
        if (mainView != null) System.arraycopy(mainView, 0, depthMainViewProjection, 0, 16);
        depthMapX[0] = map[0];
        depthMapX[1] = map[1];
        depthMapX[2] = map[2];
        depthMapX[3] = 1f / Math.max(1, viewWidth);
        depthMapY[0] = map[3];
        depthMapY[1] = map[4];
        depthMapY[2] = map[5];
        depthMapY[3] = 1f / Math.max(1, viewHeight);
        System.arraycopy(eye, 0, occlusionEye, 0, 3);
        System.arraycopy(forward, 0, occlusionForward, 0, 3);
    }

    /** Occlusion off for what is drawn next (the bow). */
    void occlusionOff() {
        occludeOn = false;
    }

    /**
     * allowed: false for what is drawn only in the sky (the archer's ships and his arrows up
     * among them). The camera's depth can't reach 30 m up: it read the sky as nearer than the
     * ships and cut every ship away, indoors and out (Jeremy, 2026-12-02: only the arrows and
     * the smoke showed). The sky mask keeps them behind trees and buildings instead.
     */
    private void bindDepth(int program, boolean allowed) {
        boolean on = occludeOn && allowed;
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_Occlude"), on ? 1f : 0f);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_Slack"), 1f);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(program, "u_ViewEye"), 1, occlusionEye, 0);
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(program, "u_Forward"), 1, occlusionForward, 0);
        if (!on) return;
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_DepthFromMain"), depthFromMain ? 1f : 0f);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "u_MainViewProjection"), 1, false, depthMainViewProjection, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, depthTexture);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "u_Depth"), 3);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "u_DepthSize"), depthWidth, depthHeight);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "u_DepthMapX"), 1, depthMapX, 0);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "u_DepthMapY"), 1, depthMapY, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
    }

    private static final float[] NO_HOUSE = {0f, 0f, 0f, 0f};

    /**
     * The house (ArWigwam.house) the next thing is part of, for HIDDEN; null: none. Seen from
     * inside it nothing real hides it at all, so the depth isn't even looked at (its walls fill
     * the screen then). Call after bindDepth.
     */
    private void bindHouse(int program, float[] house) {
        int at = GLES20.glGetUniformLocation(program, "u_House");
        if (house == null || !occludeOn) {
            GLES20.glUniform4fv(at, 1, NO_HOUSE, 0);
            return;
        }
        float x = row(house, 0, occlusionEye);
        float y = row(house, 4, occlusionEye);
        float z = row(house, 8, occlusionEye);
        if (within(house, occlusionEye)) GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_Occlude"), 0f);
        GLES20.glUniform4f(at, x, y, z, 1f);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "u_HouseX"), 1, house, 0);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "u_HouseY"), 1, house, 4);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "u_HouseZ"), 1, house, 8);
    }

    private static boolean within(float[] house, float[] point) {
        float x = row(house, 0, point);
        float z = row(house, 8, point);
        return x * x + z * z < 1f && row(house, 4, point) < 1.1f;
    }

    private static float row(float[] rows, int from, float[] point) {
        return rows[from] * point[0] + rows[from + 1] * point[1] + rows[from + 2] * point[2] + rows[from + 3];
    }

    private int skyMask;
    private int skyMaskWidth;
    private int skyMaskHeight;
    private boolean skyMaskOn;
    private final float[] skyMapX = {1f, 0f, 0f, 1f};
    private final float[] skyMapY = {0f, 1f, 0f, 1f};
    private final float[] camMapX = {1f, 0f, 0f, 0f};
    private final float[] camMapY = {0f, 1f, 0f, 0f};

    /** The camera's labels, width by height pairs of bytes from the top left: sky (255 or 0), then sky or trees (255 or 0). */
    void uploadSkyMask(java.nio.ByteBuffer alpha, int width, int height) {
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
        alpha.position(0);
        if (skyMask != 0 && width == skyMaskWidth && height == skyMaskHeight) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, skyMask);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, width, height, GLES20.GL_LUMINANCE_ALPHA, GLES20.GL_UNSIGNED_BYTE, alpha);
        } else {
            if (skyMask != 0) GLES20.glDeleteTextures(1, new int[] {skyMask}, 0);
            int[] ids = new int[1];
            GLES20.glGenTextures(1, ids, 0);
            skyMask = ids[0];
            skyMaskWidth = width;
            skyMaskHeight = height;
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, skyMask);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE_ALPHA, width, height, 0, GLES20.GL_LUMINANCE_ALPHA,
                GLES20.GL_UNSIGNED_BYTE, alpha);
        }
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4);
    }

    /**
     * Turns the sky mask on (with map: the view-to-mask rows ax, bx, cx, ay, by, cy; camera: the
     * same into the camera's picture, or null; skyBrightness: the sky's brightness there, 0 to
     * 1, or 0 to go by the labels alone; and the view's size in pixels) or off (on false:
     * sky-only things show everywhere).
     */
    void setSkyMask(boolean on, float[] map, float[] camera, float skyBrightness, int viewWidth, int viewHeight) {
        skyMaskOn = on && skyMask != 0;
        if (!skyMaskOn) return;
        boolean keyed = camera != null && skyBrightness > 0f;
        camMapX[0] = keyed ? camera[0] : 0f;
        camMapX[1] = keyed ? camera[1] : 0f;
        camMapX[2] = keyed ? camera[2] : 0f;
        camMapX[3] = keyed ? skyBrightness : 0f;
        camMapY[0] = keyed ? camera[3] : 0f;
        camMapY[1] = keyed ? camera[4] : 0f;
        camMapY[2] = keyed ? camera[5] : 0f;
        skyMapX[0] = map[0];
        skyMapX[1] = map[1];
        skyMapX[2] = map[2];
        skyMapX[3] = 1f / Math.max(1, viewWidth);
        skyMapY[0] = map[3];
        skyMapY[1] = map[4];
        skyMapY[2] = map[5];
        skyMapY[3] = 1f / Math.max(1, viewHeight);
    }

    private void bindSky(int program, boolean skyOnly) {
        boolean on = skyOnly && skyMaskOn;
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_SkyOnly"), on ? 1f : 0f);
        if (!on) return;
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, skyMask);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "u_SkyMask"), 1);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "u_SkyMapX"), 1, skyMapX, 0);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "u_SkyMapY"), 1, skyMapY, 0);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "u_CamMapX"), 1, camMapX, 0);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "u_CamMapY"), 1, camMapY, 0);
        if (camMapX[3] > 0f) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexture);
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
    }

    void updateTexture(String key, Bitmap bitmap) {
        int[] entry = textures.get(key);
        if (entry != null && entry[1] == bitmap.getWidth() && entry[2] == bitmap.getHeight()) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, entry[0]);
            GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap);
            return;
        }
        if (entry != null) GLES20.glDeleteTextures(1, entry, 0);
        int[] ids = new int[1];
        GLES20.glGenTextures(1, ids, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0);
        textures.put(key, new int[] {ids[0], bitmap.getWidth(), bitmap.getHeight()});
    }

    int texture(String key) {
        int[] entry = textures.get(key);
        return entry == null ? 0 : entry[0];
    }

    /** Height / width of an uploaded texture, or 0 when it is not ready. */
    float aspect(String key) {
        int[] entry = textures.get(key);
        return entry == null || entry[1] == 0 ? 0f : entry[2] / (float) entry[1];
    }

    boolean hasTexture(String key) {
        return textures.containsKey(key);
    }

    private static FloatBuffer buffer(float[] values) {
        FloatBuffer buffer = ByteBuffer.allocateDirect(values.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        buffer.put(values).position(0);
        return buffer;
    }

    private static int program(String vertexSource, String fragmentSource) {
        int program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, vertexSource));
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, fragmentSource));
        GLES20.glLinkProgram(program);
        int[] status = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) throw new IllegalStateException("AR shader link failed: " + GLES20.glGetProgramInfoLog(program));
        return program;
    }

    private static int shader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) throw new IllegalStateException("AR shader compile failed: " + GLES20.glGetShaderInfoLog(shader));
        return shader;
    }
}
