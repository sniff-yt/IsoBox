"""
IsoBox Workbench — Minimal Industrial-Design Blender 4.0 Asset Generator
Exports clean, matte, realistic PC hardware & desk peripherals (mechanical keyboard,
ergonomic mouse, studio display, Founders-style GPU, matte tower cooler, DDR5 RAM,
NVMe SSD, PSU, minimalist gateway router) as binary glTF 2.0 (.glb).

Run:
    blender --background --python-exit-code 1 --python tools/blender/generate_workshop_models.py
"""
import math
import os
import bpy
import bmesh

OUT_DIR = os.path.abspath(
    os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main", "assets", "workshop", "models")
)
os.makedirs(OUT_DIR, exist_ok=True)


def clear_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def make_mat(name, base_color=(0.2, 0.2, 0.2, 1.0), metallic=0.0, roughness=0.5, emission=None, emission_strength=0.0):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = base_color
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness
    if emission is not None and emission_strength > 0:
        bsdf.inputs["Emission Color"].default_value = emission
        bsdf.inputs["Emission Strength"].default_value = emission_strength
    return mat


def add_bevel(obj, width=0.015, segments=2):
    mod = obj.modifiers.new(name="Bevel", type="BEVEL")
    mod.width = width
    mod.segments = segments
    mod.limit_method = "ANGLE"
    mod.angle_limit = math.radians(30)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.modifier_apply(modifier=mod.name)
    for p in obj.data.polygons:
        p.use_smooth = True


def add_box(name, size, loc=(0, 0, 0), rot=(0, 0, 0), mat=None, bevel=0.0, segs=2):
    bpy.ops.mesh.primitive_cube_add(size=1.0, location=loc, rotation=rot)
    obj = bpy.context.active_object
    obj.name = name
    obj.scale = size
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if bevel > 0:
        add_bevel(obj, bevel, segs)
    if mat:
        obj.data.materials.append(mat)
    return obj


def add_cyl(name, radius, depth, loc=(0, 0, 0), rot=(0, 0, 0), verts=28, mat=None, bevel=0.0):
    bpy.ops.mesh.primitive_cylinder_add(vertices=verts, radius=radius, depth=depth, location=loc, rotation=rot)
    obj = bpy.context.active_object
    obj.name = name
    if bevel > 0:
        add_bevel(obj, bevel, 2)
    for p in obj.data.polygons:
        p.use_smooth = True
    if mat:
        obj.data.materials.append(mat)
    return obj


def build_axial_fan(prefix, radius, depth, loc, rot_euler, frame_mat, blade_mat, hub_mat, blades=9):
    parent = bpy.data.objects.new(prefix, None)
    bpy.context.collection.objects.link(parent)
    parent.location = loc
    parent.rotation_euler = rot_euler

    bm = bmesh.new()
    segs = 32
    r_out = radius
    r_in = radius * 0.88
    h = depth * 0.5
    ring_verts = []
    for i in range(segs):
        a = 2 * math.pi * i / segs
        ca, sa = math.cos(a), math.sin(a)
        v0 = bm.verts.new((ca * r_in, sa * r_in, -h))
        v1 = bm.verts.new((ca * r_out, sa * r_out, -h))
        v2 = bm.verts.new((ca * r_out, sa * r_out, h))
        v3 = bm.verts.new((ca * r_in, sa * r_in, h))
        ring_verts.append((v0, v1, v2, v3))
    for i in range(segs):
        a0, a1, a2, a3 = ring_verts[i]
        b0, b1, b2, b3 = ring_verts[(i + 1) % segs]
        bm.faces.new((a0, a1, b1, b0))
        bm.faces.new((a1, a2, b2, b1))
        bm.faces.new((a2, a3, b3, b2))
        bm.faces.new((a3, a0, b0, b3))
    mesh = bpy.data.meshes.new(f"{prefix}_RingMesh")
    bm.to_mesh(mesh)
    bm.free()
    ring_obj = bpy.data.objects.new(f"{prefix}_Ring", mesh)
    bpy.context.collection.objects.link(ring_obj)
    ring_obj.data.materials.append(frame_mat)
    for p in ring_obj.data.polygons:
        p.use_smooth = True
    ring_obj.parent = parent

    rotor = bpy.data.objects.new(f"FanRotor_{prefix}", None)
    bpy.context.collection.objects.link(rotor)
    rotor.parent = parent

    hub = add_cyl(f"{prefix}_Hub", radius * 0.27, depth * 0.72, (0, 0, 0), verts=22, mat=hub_mat)
    hub.parent = rotor

    for i in range(blades):
        angle = 2 * math.pi * i / blades
        blade = add_box(
            f"{prefix}_Blade_{i}",
            (radius * 0.62, radius * 0.22, depth * 0.065),
            loc=(math.cos(angle) * radius * 0.52, math.sin(angle) * radius * 0.52, 0),
            rot=(math.radians(30), 0, angle),
            mat=blade_mat,
            bevel=0.003,
            segs=1,
        )
        blade.parent = rotor
    return parent


def export_glb(filename):
    bpy.ops.object.select_all(action="SELECT")
    out_path = os.path.join(OUT_DIR, filename)
    bpy.ops.export_scene.gltf(
        filepath=out_path,
        export_format="GLB",
        use_selection=True,
        export_yup=True,
        export_apply=True,
        export_texcoords=True,
        export_normals=True,
        export_materials="EXPORT",
    )
    size_kb = os.path.getsize(out_path) / 1024
    print(f"[Blender] Exported {filename} ({size_kb:.1f} KB)")


def make_gpu_rtx():
    """Minimal Founders-Edition-inspired dual-slot GPU (matte gunmetal unibody + titanium trim + fine fins)."""
    clear_scene()
    m_body = make_mat("GPU_Gunmetal", (0.14, 0.15, 0.17, 1), metallic=0.82, roughness=0.34)
    m_trim = make_mat("GPU_Titanium", (0.48, 0.50, 0.53, 1), metallic=0.92, roughness=0.28)
    m_fin = make_mat("GPU_Fins", (0.09, 0.10, 0.11, 1), metallic=0.88, roughness=0.32)
    m_copper = make_mat("GPU_Copper", (0.76, 0.45, 0.28, 1), metallic=0.94, roughness=0.25)
    m_gold = make_mat("GPU_Gold", (0.86, 0.68, 0.24, 1), metallic=0.95, roughness=0.24)
    m_blade = make_mat("GPU_Blade", (0.06, 0.065, 0.075, 1), metallic=0.25, roughness=0.45)
    m_hub = make_mat("GPU_Hub", (0.62, 0.64, 0.68, 1), metallic=0.94, roughness=0.18)
    m_steel = make_mat("GPU_Steel", (0.72, 0.74, 0.76, 1), metallic=0.94, roughness=0.24)
    m_black = make_mat("GPU_Port", (0.03, 0.035, 0.04, 1), metallic=0.1, roughness=0.6)
    m_led = make_mat("GPU_WhiteLED", (0.94, 0.94, 0.92, 1), metallic=0.1, roughness=0.2,
                     emission=(0.95, 0.93, 0.88, 1), emission_strength=1.6)

    # Outer titanium hourglass unibody frame
    add_box("GPU_FrameTop", (0.74, 1.88, 0.045), (0, 0, 0.135), mat=m_trim, bevel=0.018, segs=3)
    add_box("GPU_FrameBot", (0.74, 1.88, 0.045), (0, 0, -0.125), mat=m_trim, bevel=0.018, segs=3)
    add_box("GPU_EndCapFront", (0.74, 0.07, 0.28), (0, 0.90, 0.005), mat=m_trim, bevel=0.018, segs=2)
    add_box("GPU_MidBridge", (0.74, 0.10, 0.26), (0, 0.0, 0.005), mat=m_trim, bevel=0.012, segs=2)
    # Matte anodized gunmetal backplate
    add_box("GPU_Backplate", (0.70, 1.82, 0.024), (0, 0, 0.16), mat=m_body, bevel=0.008, segs=2)
    # Fine vertical fin stack array inside
    for i in range(26):
        fy = -0.80 + i * (1.60 / 25)
        add_box(f"Fin_{i}", (0.67, 0.014, 0.21), (0, fy, 0.005), mat=m_fin)
    # Subtle copper heatpipe cores
    for idx, xoff in enumerate([-0.18, 0.0, 0.18]):
        add_cyl(f"Pipe_{idx}", 0.018, 1.72, (xoff, 0, -0.02), rot=(math.pi / 2, 0, 0), verts=14, mat=m_copper)
    # Clean minimalist side badge strip & power socket (facing +X out toward glass!)
    add_box("GPU_SideBadge", (0.02, 0.42, 0.03), (0.372, -0.22, 0.075), mat=m_led, bevel=0.004)
    add_box("GPU_PwrSocket", (0.045, 0.14, 0.06), (0.37, 0.46, 0.085), mat=m_black, bevel=0.006)
    # Rear stainless steel I/O bracket + DP/HDMI ports
    add_box("GPU_IOBracket", (0.78, 0.026, 0.38), (0, -0.95, 0.0), mat=m_steel, bevel=0.005)
    for k, px in enumerate([-0.20, -0.06, 0.08, 0.22]):
        add_box(f"Port_{k}", (0.08, 0.02, 0.03), (px, -0.965, 0.05), mat=m_black)
    # Gold PCIe x16 connector (-X side into motherboard)
    add_box("GPU_PCIe", (0.065, 0.86, 0.022), (-0.39, -0.32, 0.015), mat=m_gold, bevel=0.003)
    # Twin clean recessed axial fans underneath
    for i, fy in enumerate([-0.46, 0.46]):
        build_axial_fan(f"GPUFan{i}", 0.275, 0.048, (0.0, fy, -0.14), (0, 0, 0), m_body, m_blade, m_hub, blades=9)

    export_glb("gpu_rtx.glb")


def make_cooler_tower():
    """Minimalist matte-black Chromax-style CPU air tower cooler with nickel heatpipe caps."""
    clear_scene()
    m_fin = make_mat("Cool_Fin", (0.12, 0.13, 0.15, 1), metallic=0.84, roughness=0.32)
    m_top = make_mat("Cool_Top", (0.08, 0.09, 0.10, 1), metallic=0.72, roughness=0.36)
    m_nickel = make_mat("Cool_Nickel", (0.76, 0.78, 0.80, 1), metallic=0.95, roughness=0.18)
    m_frame = make_mat("Cool_Frame", (0.07, 0.08, 0.09, 1), metallic=0.3, roughness=0.52)
    m_blade = make_mat("Cool_Blade", (0.05, 0.055, 0.06, 1), metallic=0.2, roughness=0.45)
    m_hub = make_mat("Cool_Hub", (0.45, 0.47, 0.50, 1), metallic=0.9, roughness=0.22)

    # Coldplate seated flush on CPU IHS
    add_box("Coldplate", (0.07, 0.42, 0.42), (0.035, 0, 0), mat=m_nickel, bevel=0.01)
    # Fin stack
    for i in range(18):
        fx = 0.20 + i * (0.64 / 17)
        add_box(f"Fin_{i}", (0.013, 0.44, 0.66), (fx, 0, 0), mat=m_fin)
    # Clean anodized top cover with 6 subtle brushed caps
    add_box("TopCap", (0.035, 0.46, 0.68), (0.86, 0, 0), mat=m_top, bevel=0.014, segs=2)
    for z_off in [-0.22, -0.13, -0.045, 0.045, 0.13, 0.22]:
        add_cyl(f"CapL_{z_off}", 0.021, 0.03, (0.88, -0.12, z_off), rot=(0, math.pi / 2, 0), verts=14, mat=m_nickel)
        add_cyl(f"CapR_{z_off}", 0.021, 0.03, (0.88, 0.12, z_off), rot=(0, math.pi / 2, 0), verts=14, mat=m_nickel)
        add_cyl(f"Pipe_{z_off}", 0.016, 0.80, (0.46, -0.08, z_off), rot=(0, math.pi / 2, 0), verts=10, mat=m_nickel)
    # Quiet matte 120mm fan mounted on front (+Y in Blender -> -Z/+Z in Three.js)
    build_axial_fan("CoolerFan0", 0.30, 0.085, (0.52, 0.28, 0), (math.pi / 2, 0, 0), m_frame, m_blade, m_hub, blades=9)

    export_glb("cooler_tower.glb")


def make_ram_ddr5():
    """Minimalist low-profile anodized DDR5 DIMM stick (no loud gamer RGB strip)."""
    clear_scene()
    m_pcb = make_mat("RAM_PCB", (0.04, 0.05, 0.06, 1), metallic=0.1, roughness=0.55)
    m_alu = make_mat("RAM_Alu", (0.14, 0.16, 0.19, 1), metallic=0.86, roughness=0.30)
    m_trim = make_mat("RAM_Trim", (0.54, 0.57, 0.61, 1), metallic=0.92, roughness=0.24)
    m_gold = make_mat("RAM_Gold", (0.86, 0.69, 0.25, 1), metallic=0.95, roughness=0.22)

    add_box("RAM_PCB", (0.14, 0.022, 0.86), (0.06, 0, 0), mat=m_pcb)
    add_box("RAM_Pins", (0.036, 0.024, 0.82), (-0.01, 0, 0), mat=m_gold)
    add_box("RAM_Shell", (0.24, 0.058, 0.88), (0.15, 0, 0), mat=m_alu, bevel=0.01, segs=2)
    add_box("RAM_TopEdge", (0.024, 0.048, 0.86), (0.28, 0, 0), mat=m_trim, bevel=0.006, segs=2)

    export_glb("ram_ddr5.glb")


def make_nvme_ssd():
    """Minimalist M.2 2280 NVMe SSD with ribbed graphite heatsink."""
    clear_scene()
    m_pcb = make_mat("NVMe_PCB", (0.04, 0.045, 0.055, 1), metallic=0.15, roughness=0.5)
    m_sink = make_mat("NVMe_Sink", (0.15, 0.16, 0.18, 1), metallic=0.86, roughness=0.30)
    m_gold = make_mat("NVMe_Gold", (0.86, 0.68, 0.24, 1), metallic=0.95, roughness=0.22)

    add_box("NVMe_PCB", (0.026, 0.72, 0.22), (0, 0, 0), mat=m_pcb)
    add_box("NVMe_Pins", (0.028, 0.055, 0.21), (0, -0.35, 0), mat=m_gold)
    add_box("NVMe_Base", (0.05, 0.60, 0.212), (0.032, 0.02, 0), mat=m_sink, bevel=0.008)
    for i in range(4):
        add_box(f"NVMe_Rib_{i}", (0.028, 0.56, 0.020), (0.062, 0.02, -0.072 + i * 0.048), mat=m_sink, bevel=0.004)

    export_glb("nvme_ssd.glb")


def make_monitor_shell():
    """Apple Studio Display-inspired minimal aluminum monitor sized to wrap 3.26x1.88 screen plane."""
    clear_scene()
    m_bezel = make_mat("Mon_Bezel", (0.06, 0.065, 0.075, 1), metallic=0.35, roughness=0.38)
    m_alum = make_mat("Mon_Alum", (0.66, 0.68, 0.71, 1), metallic=0.92, roughness=0.24)

    # Outer thin anodized aluminum frame + dark glass front border (screen sits at Z=1.78, Y=-0.07)
    add_box("Mon_AlumBack", (3.42, 0.085, 2.04), (0, 0.015, 1.78), mat=m_alum, bevel=0.028, segs=3)
    add_box("Mon_FrontBezel", (3.38, 0.028, 2.00), (0, -0.035, 1.78), mat=m_bezel, bevel=0.01, segs=2)
    # Tapered minimalist aluminum stand column + clean chamfered footplate
    add_box("Mon_Arm", (0.28, 0.065, 1.48), (0, 0.26, 0.78), rot=(math.radians(-6), 0, 0), mat=m_alum, bevel=0.018, segs=2)
    add_box("Mon_Base", (1.28, 0.80, 0.038), (0, 0.14, 0.019), mat=m_alum, bevel=0.016, segs=2)
    add_box("Mon_Hinge", (0.34, 0.12, 0.24), (0, 0.10, 1.56), mat=m_alum, bevel=0.02, segs=2)

    export_glb("monitor_shell.glb")


def make_keyboard():
    """Minimalist 65% CNC aluminum mechanical keyboard with sculpted individual PBT keycaps."""
    clear_scene()
    m_case = make_mat("KB_Alum", (0.22, 0.24, 0.27, 1), metallic=0.88, roughness=0.28)
    m_plate = make_mat("KB_Plate", (0.08, 0.09, 0.10, 1), metallic=0.55, roughness=0.42)
    m_alpha = make_mat("KB_Alpha", (0.16, 0.18, 0.20, 1), metallic=0.04, roughness=0.68)
    m_mod = make_mat("KB_Mod", (0.10, 0.11, 0.13, 1), metallic=0.04, roughness=0.70)
    m_esc = make_mat("KB_Esc", (0.76, 0.34, 0.18, 1), metallic=0.05, roughness=0.60)  # muted terracotta Esc accent

    # Angled aluminum chassis wedge (sits flat on desk mat, width=2.48, depth=0.88)
    add_box("KB_Base", (2.52, 0.90, 0.095), (0, 0, 0.055), rot=(math.radians(5), 0, 0), mat=m_case, bevel=0.022, segs=2)
    add_box("KB_Plate", (2.38, 0.78, 0.025), (0, 0, 0.10), rot=(math.radians(5), 0, 0), mat=m_plate)

    # 5 rows of beveled PBT keycaps
    row_defs = [
        # (y_local, list of (width_u, mat))
        (0.28, [(1.0, m_esc)] + [(1.0, m_alpha)] * 12 + [(1.8, m_mod)]),
        (0.14, [(1.4, m_mod)] + [(1.0, m_alpha)] * 12 + [(1.4, m_mod)]),
        (0.00, [(1.7, m_mod)] + [(1.0, m_alpha)] * 11 + [(2.1, m_mod)]),
        (-0.14, [(2.1, m_mod)] + [(1.0, m_alpha)] * 10 + [(2.7, m_mod)]),
        (-0.28, [(1.25, m_mod), (1.25, m_mod), (1.25, m_mod), (6.1, m_alpha), (1.25, m_mod), (1.25, m_mod), (1.25, m_mod), (1.20, m_mod)]),
    ]
    unit = 0.156
    tilt = math.radians(5)
    for y_loc, keys in row_defs:
        total_w = sum(w for w, _ in keys) * unit
        cx = -total_w / 2
        z_row = 0.132 + y_loc * math.tan(tilt)
        for ki, (wu, kmat) in enumerate(keys):
            kw = wu * unit
            add_box(
                f"Key_{y_loc:.2f}_{ki}",
                (kw - 0.018, 0.122, 0.055),
                loc=(cx + kw / 2, y_loc, z_row),
                rot=(tilt, 0, 0),
                mat=kmat,
                bevel=0.012,
                segs=1,
            )
            cx += kw

    export_glb("keyboard.glb")


def make_mouse():
    """Sculpted minimalist wireless ergonomic mouse with split click paddles & aluminum scroll wheel."""
    clear_scene()
    m_shell = make_mat("Mouse_Shell", (0.14, 0.15, 0.17, 1), metallic=0.12, roughness=0.50)
    m_wheel = make_mat("Mouse_Wheel", (0.62, 0.65, 0.69, 1), metallic=0.92, roughness=0.22)
    m_seam = make_mat("Mouse_Seam", (0.04, 0.045, 0.05, 1), metallic=0.2, roughness=0.6)

    # Lower contoured skirt
    bpy.ops.mesh.primitive_uv_sphere_add(segments=24, ring_count=16, radius=0.34, location=(0, 0, 0.04))
    body = bpy.context.active_object
    body.name = "Mouse_Body"
    body.scale = (0.92, 1.54, 0.56)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    # Flatten bottom below Z=0 so mouse rests flush on desk mat
    bm = bmesh.new()
    bm.from_mesh(body.data)
    for v in bm.verts:
        if v.co.z < 0.0:
            v.co.z = 0.0
        # Slight rear hump taper toward front buttons (-Y is front facing monitor)
        if v.co.y < 0:
            v.co.z *= 0.86
    bm.to_mesh(body.data)
    bm.free()
    for p in body.data.polygons:
        p.use_smooth = True
    body.data.materials.append(m_shell)

    # Center split seam & scroll wheel
    add_box("Mouse_Seam", (0.012, 0.42, 0.06), (0, -0.22, 0.16), mat=m_seam)
    add_cyl("Mouse_Wheel", 0.045, 0.048, (0, -0.25, 0.18), rot=(0, math.pi / 2, 0), verts=22, mat=m_wheel, bevel=0.008)

    export_glb("mouse.glb")


def make_router_wifi6e():
    """Minimalist matte studio mesh gateway (clean rounded design, zero gamer spikes)."""
    clear_scene()
    m_body = make_mat("GW_Body", (0.86, 0.86, 0.84, 1), metallic=0.08, roughness=0.45)
    m_top = make_mat("GW_Top", (0.78, 0.79, 0.78, 1), metallic=0.22, roughness=0.38)
    m_port = make_mat("GW_Port", (0.12, 0.13, 0.15, 1), metallic=0.3, roughness=0.55)
    m_led = make_mat("GW_LED", (0.35, 0.78, 0.56, 1), metallic=0.1, roughness=0.2,
                     emission=(0.35, 0.78, 0.56, 1), emission_strength=1.4)

    add_box("GW_Shell", (0.82, 0.54, 0.34), (0, 0, 0.17), mat=m_body, bevel=0.075, segs=3)
    add_box("GW_TopInset", (0.68, 0.40, 0.02), (0, 0, 0.34), mat=m_top, bevel=0.01, segs=2)
    add_cyl("GW_StatusLED", 0.018, 0.015, (0, -0.272, 0.17), rot=(math.pi / 2, 0, 0), verts=14, mat=m_led)
    for i, px in enumerate([-0.18, -0.06, 0.06, 0.18]):
        add_box(f"GW_RJ45_{i}", (0.07, 0.025, 0.055), (px, 0.27, 0.09), mat=m_port)

    export_glb("router_wifi6e.glb")


def make_psu():
    """Minimalist matte-charcoal modular ATX power supply unit."""
    clear_scene()
    m_body = make_mat("PSU_Body", (0.12, 0.13, 0.15, 1), metallic=0.72, roughness=0.36)
    m_trim = make_mat("PSU_Trim", (0.28, 0.30, 0.33, 1), metallic=0.82, roughness=0.30)
    m_sock = make_mat("PSU_Sock", (0.04, 0.045, 0.05, 1), metallic=0.1, roughness=0.6)

    add_box("PSU_Shell", (0.94, 1.06, 0.62), (0, 0, 0), mat=m_body, bevel=0.028, segs=2)
    # Side brushed label plate
    add_box("PSU_Plate", (0.015, 0.72, 0.28), (0.472, 0, 0), mat=m_trim, bevel=0.005)
    # Modular socket cluster on front (+Y)
    for r in [-0.12, 0.12]:
        for c in [-0.26, -0.06, 0.14, 0.30]:
            add_box(f"Mod_{r}_{c}", (0.12, 0.03, 0.10), (c, 0.535, r), mat=m_sock)

    export_glb("psu.glb")


def make_cpu_chip():
    """Minimalist desktop CPU package (substrate PCB, chamfered nickel IHS, orientation arrow)."""
    clear_scene()
    m_pcb = make_mat("CPU_PCB", (0.05, 0.14, 0.10, 1), metallic=0.18, roughness=0.45)
    m_ihs = make_mat("CPU_IHS", (0.76, 0.78, 0.80, 1), metallic=0.94, roughness=0.22)
    m_gold = make_mat("CPU_Gold", (0.88, 0.70, 0.24, 1), metallic=0.96, roughness=0.20)

    # Substrate PCB seated flush vertically along X (facing +X out of motherboard socket)
    add_box("CPU_Sub", (0.022, 0.34, 0.34), (0.011, 0, 0), mat=m_pcb, bevel=0.004)
    # Recessed brushed-nickel IHS spreader
    add_box("CPU_IHS_Base", (0.030, 0.26, 0.26), (0.032, 0, 0), mat=m_ihs, bevel=0.012, segs=2)
    add_box("CPU_IHS_Top", (0.014, 0.21, 0.21), (0.050, 0, 0), mat=m_ihs, bevel=0.008, segs=2)
    # Tiny gold corner alignment triangle indicator
    add_box("CPU_AlignArrow", (0.008, 0.032, 0.032), (0.026, -0.142, -0.142), mat=m_gold, bevel=0.002)

    export_glb("cpu_chip.glb")


def make_case_fan():
    """Sculpted 120mm minimalist chassis fan with corner vibration pads and spinning rotor."""
    clear_scene()
    m_frame = make_mat("CFan_Frame", (0.14, 0.15, 0.17, 1), metallic=0.25, roughness=0.46)
    m_pad = make_mat("CFan_Pad", (0.30, 0.32, 0.36, 1), metallic=0.05, roughness=0.80)
    m_blade = make_mat("CFan_Blade", (0.18, 0.20, 0.23, 1), metallic=0.20, roughness=0.42)
    m_hub = make_mat("CFan_Hub", (0.64, 0.67, 0.72, 1), metallic=0.92, roughness=0.22)

    build_axial_fan("CaseFan0", 0.36, 0.10, (0, 0, 0), (0, 0, 0), m_frame, m_blade, m_hub, blades=9)
    # Minimal corner rubber dampers
    for sx in (-0.30, 0.30):
        for sy in (-0.30, 0.30):
            add_box(f"CFan_Pad_{sx}_{sy}", (0.12, 0.12, 0.115), (sx, sy, 0), mat=m_pad, bevel=0.018)

    export_glb("case_fan.glb")


def make_sata_ssd():
    """Minimalist 2.5-inch brushed-graphite SATA SSD with recessed gold edge connectors."""
    clear_scene()
    m_body = make_mat("SSD_Body", (0.18, 0.20, 0.23, 1), metallic=0.78, roughness=0.32)
    m_band = make_mat("SSD_Band", (0.32, 0.36, 0.42, 1), metallic=0.88, roughness=0.26)
    m_gold = make_mat("SSD_Gold", (0.88, 0.70, 0.24, 1), metallic=0.95, roughness=0.22)

    add_box("SSD_Shell", (0.06, 0.68, 0.46), (0.03, 0, 0), mat=m_body, bevel=0.012, segs=2)
    add_box("SSD_Trim", (0.012, 0.56, 0.08), (0.062, 0, 0.12), mat=m_band, bevel=0.004)
    add_box("SSD_SATA_Data", (0.018, 0.03, 0.10), (0.015, -0.34, -0.10), mat=m_gold)
    add_box("SSD_SATA_Pwr", (0.018, 0.03, 0.18), (0.015, -0.34, 0.08), mat=m_gold)

    export_glb("sata_ssd.glb")


def make_mb_heatsink():
    """Minimalist ATX VRM heatsink, anodized I/O shroud, CMOS coin cell, and chipset block."""
    clear_scene()
    m_alu = make_mat("MB_Alu", (0.20, 0.22, 0.26, 1), metallic=0.88, roughness=0.30)
    m_silver = make_mat("MB_Silver", (0.76, 0.79, 0.83, 1), metallic=0.95, roughness=0.18)
    m_slot = make_mat("MB_Slot", (0.06, 0.07, 0.09, 1), metallic=0.25, roughness=0.52)

    # Tall rear I/O VRM armor along -Y (rear edge) and top VRM fin strip
    add_box("MB_IO_Shroud", (0.20, 0.26, 0.74), (0.10, -0.68, 0.48), mat=m_alu, bevel=0.018, segs=2)
    add_box("MB_Top_VRM", (0.16, 0.54, 0.16), (0.08, -0.16, 0.78), mat=m_alu, bevel=0.014, segs=2)
    # Brushed chipset heatsink block (lower right)
    add_box("MB_Chipset", (0.08, 0.46, 0.40), (0.04, 0.46, -0.58), mat=m_alu, bevel=0.012, segs=2)
    add_box("MB_Chipset_Cap", (0.015, 0.34, 0.06), (0.085, 0.46, -0.46), mat=m_silver, bevel=0.004)
    # Armored PCIe x16 primary slot
    add_box("MB_PCIe_Armor", (0.07, 0.86, 0.07), (0.035, -0.22, -0.34), mat=m_silver, bevel=0.006)
    add_box("MB_PCIe_Inner", (0.075, 0.80, 0.035), (0.038, -0.22, -0.34), mat=m_slot)
    # CR2032 CMOS coin battery
    add_cyl("MB_CMOS", 0.075, 0.022, (0.02, 0.18, -0.66), rot=(0, math.pi / 2, 0), verts=22, mat=m_silver)

    export_glb("mb_heatsink.glb")


if __name__ == "__main__":
    print(f"[Blender] Output directory: {OUT_DIR}")
    make_gpu_rtx()
    make_cooler_tower()
    make_ram_ddr5()
    make_nvme_ssd()
    make_monitor_shell()
    make_keyboard()
    make_mouse()
    make_router_wifi6e()
    make_psu()
    make_cpu_chip()
    make_case_fan()
    make_sata_ssd()
    make_mb_heatsink()
    print("[Blender] All 13 minimal industrial-design GLB models exported!")
