"""The animals that come by in AR (ArAnimals), copied from the headset map's own models.

The models are ours (web repo scripts/quest/build-animals.py makes assets/quest/animals.bin). This takes the ones AR
shows and writes each to app/src/main/assets/ar/animals/<name>.bin (a bird in the air: <name>-fly.bin), so the app reads
only the animal that comes. ArAnimalShape.read reads them. Little endian:
  int32 points, triangles, gait (0 none, 1 walks, 2 hops)
  float32 reach, high, stride, wave (3), beat (3), joints 1 to 8 (x, y, z each)
  int16 x, y, z, 0 a point (/ 32767 * reach); uint8 red, green, blue, limb a point; uint8 how far a point follows its limb,
  padded to 4; uint16 the triangles' corners.
Run: python scripts/copy-animals.py [path to animals.bin]
"""
import json, os, struct, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOURCE = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "..", "_otd_posts_20261215", "assets", "quest", "animals.bin")
WANTED = ["white-tailed-deer", "eastern-cottontail", "raccoon", "eastern-box-turtle", "snakes", "wild-turkey", "quail", "partridge",
          "eagle+fly", "osprey+fly", "gull+fly", "crow+fly", "dove+fly", "american-black-duck+fly", "geese+fly"]

data = open(SOURCE, "rb").read()
base = 4 + struct.unpack_from("<I", data)[0]
models = {one["name"]: one for one in json.loads(data[4:base])}
out = os.path.join(ROOT, "app", "src", "main", "assets", "ar", "animals")
os.makedirs(out, exist_ok=True)
total = 0
for name in WANTED:
    one = models[name]
    points, triangles = one["points"], one["triangles"]
    start = base + one["at"]
    end = start + (points * 13 + 3) // 4 * 4 + triangles * 6
    gait = 2 if one.get("gait") == "hop" else 1 if one.get("stride") else 0
    joints = one.get("joints") or {}
    numbers = [one["reach"], one["high"], one.get("stride") or 0, *(one.get("wave") or [0, 0, 0]), *(one.get("beat") or [0, 0, 0])]
    for limb in range(1, 9):
        numbers += joints.get(str(limb), [0, 0, 0])
    raw = struct.pack("<3i", points, triangles, gait) + struct.pack("<%df" % len(numbers), *numbers) + data[start:end]
    with open(os.path.join(out, name.replace("+", "-") + ".bin"), "wb") as file:
        file.write(raw)
    total += len(raw)
    print(f"{name}: {points} points, {triangles} triangles, {len(raw) / 1024:.1f} KB")
print(f"{len(WANTED)} animals, {total / 1024:.0f} KB")
