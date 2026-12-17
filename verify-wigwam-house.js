// The real world must not cut through the AR wigwam (Jeremy, 2026-12-16: "the real world object blocker is really
// glitching out and you shouldnt see the outside objects in the wigwam"). Its walls fill a room, so whatever real
// stands where it stands would hide pieces of it: every part of it carries its house (ArWigwam.house), which the
// shaders' HIDDEN leaves alone.
const fs = require("fs");
const read = (name) => fs.readFileSync(`app/src/main/java/com/nativelongisland/onthissite/${name}.java`, "utf8").replace(/\r\n/g, "\n");
const wrong = [];
const need = (ok, what) => { if (!ok) wrong.push(what); };
const body = (text, head) => {
  const from = text.indexOf(head);
  if (from < 0) return "";
  let depth = 0;
  for (let i = text.indexOf("{", text.indexOf(")", from)); i < text.length; i++) {
    if (text[i] === "{") depth++;
    else if (text[i] === "}" && --depth === 0) return text.slice(from, i + 1);
  }
  return "";
};

const gl = read("ArGl");
need(/mix\(u_House\.xyz, v_House, real \/ v_Depth\)/.test(gl), "ArGl's HIDDEN no longer asks whether the real thing stands in the house");
need((gl.match(/\+ HOUSE_VERTEX\n/g) || []).length === 2 && (gl.match(/\+ HOUSE_POINT\n/g) || []).length === 2,
  "both vertex shaders (pictures and 3D things) need HOUSE_VERTEX and HOUSE_POINT");
need(/bindHouse\(meshProgram, draw\.house\)/.test(body(gl, "void drawMesh(")), "drawMesh does not bind the house");
need(/bindHouse\(quadProgram, house\)/.test(gl), "drawQuad does not bind the house");
need(/"u_Slack"\), STICKER_SLACK\)/.test(body(gl, "void drawShadow(")), "a shadow lying on the floor needs a sticker's slack");

const wigwam = read("ArWigwam");
const meshes = body(wigwam, "static void addMeshes(");
need((meshes.match(/meshes\.add\(/g) || []).length === (meshes.match(/draw\.house = house;/g) || []).length, "a mesh of the wigwam has no house");
for (const where of ["static void addQuads(", "private static void doorLight(", "private static void stew("]) {
  for (const line of body(wigwam, where).split(/;\n/)) {
    if (!/new Quad\(|quads\.add\(flat\(/.test(line)) continue;
    // The plume is out in the room's own air, and the sky is drawn only from inside.
    if (/"wig:sky"|\bpuff\b/.test(line)) continue;
    need(/\.housed\(/.test(line), `a picture of the wigwam's can be cut by the real world: ${line.trim().split("\n").pop().trim().slice(0, 90)}`);
  }
}

const ar = read("ArActivity");
need((ar.match(/draw\.occlude, draw\.clip, draw\.house\)/g) || []).length === 2, "the screen and the video must both pass the house on");
need(/draw\.house = quad\.inHouse \? house : null;/.test(ar), "addWigwamDraws does not give its pictures their house");

if (wrong.length) {
  console.error(wrong.map((line) => `- ${line}`).join("\n"));
  process.exit(1);
}
console.log("The AR wigwam's house rule holds: nothing real standing where it stands cuts through it.");
