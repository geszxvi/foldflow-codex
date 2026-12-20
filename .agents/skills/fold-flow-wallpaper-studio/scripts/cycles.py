"""Blender background renderer. No changes to user preferences."""
import argparse
from pathlib import Path
import sys
import bpy


def configure(scene, samples):
    prefs = bpy.context.preferences.addons["cycles"].preferences
    prefs.compute_device_type = "OPTIX"
    prefs.refresh_devices()
    for dev in prefs.devices:
        dev.use = dev.type == "OPTIX"
    devices = [d.name for d in prefs.devices if d.use]
    if not devices:
        raise RuntimeError("No OptiX GPU. Check the NVIDIA driver or use a compatible render host.")
    print("OptiX only:", devices, flush=True)
    r = scene.render
    r.engine = "CYCLES"
    c = scene.cycles
    c.device = "GPU"
    c.samples = samples
    c.use_adaptive_sampling = True
    c.adaptive_threshold = .008
    c.use_denoising = True
    c.denoiser = "OPENIMAGEDENOISE"
    c.use_animated_seed = False
    r.fps, r.fps_base = 60, 1
    r.resolution_percentage = 100
    r.pixel_aspect_x = r.pixel_aspect_y = 1
    r.use_border = False
    r.use_persistent_data = True
    r.film_transparent = False
    r.image_settings.file_format = "PNG"
    r.image_settings.color_mode = "RGB"
    r.image_settings.color_depth = "16"
    r.image_settings.compression = 15
    r.use_file_extension = True


def library(folder):
    mat = bpy.data.materials.new("FF Metal Plate 4K")
    tree = mat.node_tree
    bsdf = tree.nodes.get("Principled BSDF")
    for j, (suffix, slot) in enumerate([("diff", "Base Color"), ("rough", "Roughness"),
                                        ("metal", "Metallic"), ("nor_gl", "Normal")]):
        tex = tree.nodes.new("ShaderNodeTexImage")
        tex.location = (-950, 450 - 360*j)
        tex.image = bpy.data.images.load(str(folder / f"metal_plate_{suffix}_4k.jpg"))
        if suffix != "diff":
            tex.image.colorspace_settings.name = "Non-Color"
        output = tex.outputs["Color"]
        if suffix == "nor_gl":
            norm = tree.nodes.new("ShaderNodeNormalMap")
            norm.location = (-520, -600)
            tree.links.new(output, norm.inputs["Color"])
            output = norm.outputs["Normal"]
        tree.links.new(output, bsdf.inputs[slot])
    world = bpy.data.worlds.new("FF Studio Small 09")
    tree = world.node_tree
    env = tree.nodes.new("ShaderNodeTexEnvironment")
    env.location = (-600, 0)
    env.image = bpy.data.images.load(str(folder / "studio_small_09_2k.hdr"))
    tree.links.new(env.outputs["Color"], tree.nodes["Background"].inputs["Color"])
    for item in (world, mat):
        item.asset_mark()
    for image in bpy.data.images:
        if image.source == "FILE" and image.filepath:
            image.pack()
    dest = folder / "studio.blend"
    if not dest.exists():
        bpy.data.libraries.write(str(dest), {mat, world}, fake_user=True)
    return mat, world


def probe(scene, folder):
    if bpy.data.filepath:
        raise ValueError("Run probe with --factory-startup and no input file")
    mat, scene.world = library(folder)
    scene.render.resolution_x, scene.render.resolution_y = 376, 420
    cube = bpy.data.objects["Cube"]
    cube.data.materials.clear()
    cube.data.materials.append(mat)
    bevel = cube.modifiers.new("Edge", "BEVEL")
    bevel.width, bevel.segments = .15, 5
    bpy.context.view_layer.objects.active = cube
    bpy.ops.rigidbody.object_add()
    cube.location.z = 1
    scene.frame_set(1)
    start = cube.matrix_world.translation.z
    for frame in range(2, 21):
        scene.frame_set(frame)
    end = cube.matrix_world.translation.z
    if not 0.35 < start-end < 0.65:
        raise RuntimeError(f"Gravity test failed: {start} -> {end}")
    print("Rigid body fall (m):", start-end)
    # Pass geometry through a real node graph in the evaluated modifier stack.
    group = bpy.data.node_groups.new("Geometry test", "GeometryNodeTree")
    for direction in ("INPUT", "OUTPUT"):
        group.interface.new_socket(name="Geometry", in_out=direction, socket_type="NodeSocketGeometry")
    a, b = group.nodes.new("NodeGroupInput"), group.nodes.new("NodeGroupOutput")
    transform = group.nodes.new("GeometryNodeTransform")
    transform.inputs["Scale"].default_value = (.95, .95, .95)
    group.links.new(a.outputs["Geometry"], transform.inputs["Geometry"])
    group.links.new(transform.outputs["Geometry"], b.inputs["Geometry"])
    cube.modifiers.new("Geometry test", "NODES").node_group = group
    bpy.context.view_layer.update()
    if abs(cube.dimensions.x - 1.9) > .001:
        raise RuntimeError("Geometry Nodes size check failed")
    print("Geometry Nodes OK")
    scene.render.filepath = str(folder / "probe.png")
    bpy.ops.render.render(write_still=True)


def render(scene, folder, scale):
    if not bpy.data.filepath or not scene.camera:
        raise ValueError("Load a prepared master .blend with an active camera")
    if scene.frame_start != 1 or scene.frame_end < 321:
        raise ValueError("Expected master frames 1..321")
    folder.mkdir(parents=True, exist_ok=False)
    r = scene.render
    r.resolution_x, r.resolution_y = 2256 * scale // 100, 2520 * scale // 100
    def write(name, t):
        scene.frame_set(int(t), subframe=t-int(t))
        r.filepath = str(folder / (name + ".png"))
        bpy.ops.render.render(write_still=True)
    # The portrait version uses the master at constant speed through the handoff.
    for i in range(1, 322):
        write(f"m{i:03}", i)
    # Ease only the cover into the exact shared pose. Unit slope at 89,
    # zero speed/acceleration at 113. Reuse the master for the boundary.
    for i in range(90, 113):
        x = (i - 89) / 24
        write(f"c{i:03}", 89 + 24 * (x + x**3 * (4 - 7*x + 3*x*x)))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("mode", choices=["probe", "render"])
    parser.add_argument("folder", type=Path)
    parser.add_argument("--scale", type=int, choices=[100, 125, 150, 200], default=125)
    parser.add_argument("--samples", type=int, default=128)
    args = parser.parse_args(sys.argv[sys.argv.index("--") + 1:])
    s = bpy.context.scene
    if args.mode == "render" and (s.render.fps != 60 or s.render.fps_base != 1):
        parser.error("Author and bake at 60 fps")
    configure(s, 8 if args.mode == "probe" else args.samples)
    if args.mode == "probe":
        probe(s, args.folder.resolve())
    else:
        render(s, args.folder.resolve(), args.scale)
