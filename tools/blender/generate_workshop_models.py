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
    """Detailed Founders-inspired dual-slot GPU: 38 fins, 4 copper pipes, backplate vents/screws, 12VHPWR, DP/HDMI."""
    clear_scene()
    m_body = make_mat("GPU_Gunmetal", (0.14, 0.15, 0.17, 1), metallic=0.82, roughness=0.32)
    m_trim = make_mat("GPU_Titanium", (0.54, 0.56, 0.60, 1), metallic=0.92, roughness=0.26)
    m_fin = make_mat("GPU_Fins", (0.09, 0.10, 0.12, 1), metallic=0.88, roughness=0.30)
    m_copper = make_mat("GPU_Copper", (0.80, 0.46, 0.27, 1), metallic=0.95, roughness=0.22)
    m_gold = make_mat("GPU_Gold", (0.88, 0.70, 0.24, 1), metallic=0.96, roughness=0.20)
    m_blade = make_mat("GPU_Blade", (0.06, 0.065, 0.075, 1), metallic=0.25, roughness=0.42)
    m_hub = make_mat("GPU_Hub", (0.68, 0.70, 0.74, 1), metallic=0.94, roughness=0.18)
    m_steel = make_mat("GPU_Steel", (0.76, 0.78, 0.80, 1), metallic=0.95, roughness=0.22)
    m_black = make_mat("GPU_Port", (0.03, 0.035, 0.04, 1), metallic=0.12, roughness=0.58)
    m_led = make_mat("GPU_WhiteLED", (0.94, 0.94, 0.98, 1), metallic=0.1, roughness=0.2,
                     emission=(0.86, 0.82, 1.0, 1), emission_strength=1.4)

    # Outer titanium hourglass unibody frame + sculpted center bridge
    add_box("GPU_FrameTop", (0.76, 1.94, 0.048), (0, 0, 0.138), mat=m_trim, bevel=0.018, segs=3)
    add_box("GPU_FrameBot", (0.76, 1.94, 0.048), (0, 0, -0.128), mat=m_trim, bevel=0.018, segs=3)
    add_box("GPU_EndCapFront", (0.76, 0.08, 0.29), (0, 0.93, 0.005), mat=m_trim, bevel=0.02, segs=2)
    add_box("GPU_MidBridge", (0.76, 0.11, 0.27), (0, -0.02, 0.005), mat=m_trim, bevel=0.014, segs=2)
    add_box("GPU_XBrace_L", (0.045, 0.92, 0.028), (-0.355, -0.48, 0.005), mat=m_trim, bevel=0.008)
    add_box("GPU_XBrace_R", (0.045, 0.92, 0.028), (-0.355, 0.44, 0.005), mat=m_trim, bevel=0.008)

    # Multi-piece matte anodized gunmetal backplate with flow-through vent grille & hex screws
    add_box("GPU_BackplateMain", (0.71, 1.24, 0.024), (0, -0.32, 0.165), mat=m_body, bevel=0.008, segs=2)
    add_box("GPU_BackplateTrim", (0.62, 0.18, 0.028), (0, -0.32, 0.167), mat=m_trim, bevel=0.005)
    add_box("GPU_BackplateEnd", (0.71, 0.56, 0.020), (0, 0.62, 0.163), mat=m_body, bevel=0.006)
    for k in range(6):
        vy = 0.42 + k * 0.072
        add_box(f"BP_Vent_{k}", (0.56, 0.024, 0.026), (0, vy, 0.165), mat=m_black)
    for sx in (-0.28, 0.28):
        for sy in (-0.82, -0.22, 0.34, 0.84):
            add_cyl(f"BP_Screw_{sx}_{sy}", 0.018, 0.012, (sx, sy, 0.178), verts=10, mat=m_steel)

    # Dense 38-fin aluminum vapor-chamber stack (split into front & rear thermal banks)
    for i in range(38):
        fy = -0.84 + i * (1.70 / 37)
        if abs(fy + 0.02) < 0.045:
            continue
        add_box(f"Fin_{i}", (0.69, 0.013, 0.215), (0, fy, 0.005), mat=m_fin)

    # 4× exposed sintered copper heatpipes sweeping through the fin array
    for idx, (xoff, zoff) in enumerate([(-0.22, -0.025), (-0.08, 0.020), (0.08, 0.020), (0.22, -0.025)]):
        add_cyl(f"Pipe_{idx}", 0.020, 1.78, (xoff, 0, zoff), rot=(math.pi / 2, 0, 0), verts=14, mat=m_copper)
        add_cyl(f"PipeCap_{idx}", 0.023, 0.024, (xoff, 0.90, zoff), rot=(math.pi / 2, 0, 0), verts=14, mat=m_copper)

    # Subtle side glowing emblem strip + recessed 12VHPWR 16-pin angled connector w/ gold pins
    add_box("GPU_SideBadge", (0.022, 0.44, 0.028), (0.382, -0.26, 0.085), mat=m_led, bevel=0.004)
    add_box("GPU_PwrSocket", (0.068, 0.19, 0.075), (0.382, 0.44, 0.078), mat=m_black, bevel=0.008)
    for r in (-0.016, 0.016):
        for p in range(6):
            add_box(f"PwrPin_{r}_{p}", (0.016, 0.012, 0.012), (0.415, 0.375 + p * 0.026, 0.078 + r), mat=m_gold)

    # Dual-slot vented stainless rear PCIe I/O bracket + 3× DisplayPort + 1× HDMI
    add_box("GPU_IOBracket", (0.80, 0.028, 0.42), (0, -0.98, 0.0), mat=m_steel, bevel=0.006)
    for k, px in enumerate([-0.24, -0.08, 0.08, 0.24]):
        add_box(f"PortShell_{k}", (0.105, 0.024, 0.042), (px, -0.996, 0.075), mat=m_steel, bevel=0.003)
        add_box(f"Port_{k}", (0.086, 0.026, 0.024), (px, -1.00, 0.075), mat=m_black)
    for row in range(3):
        for col in range(5):
            add_box(f"IOVent_{row}_{col}", (0.09, 0.032, 0.022), (-0.24 + col * 0.12, -0.98, -0.03 - row * 0.055), mat=m_black)

    # Gold PCIe x16 edge connector (-X side)
    add_box("GPU_PCIe", (0.068, 0.88, 0.024), (-0.40, -0.32, 0.015), mat=m_gold, bevel=0.003)

    # Twin 11-blade swept axial fans underneath with brushed aluminum spinner hubs
    for i, fy in enumerate([-0.48, 0.46]):
        build_axial_fan(f"GPUFan{i}", 0.285, 0.052, (0.0, fy, -0.142), (0, 0, 0), m_body, m_blade, m_hub, blades=11)

    export_glb("gpu_rtx.glb")


def make_cooler_tower():
    """Detailed matte-black dual-bank CPU air tower cooler: 24 fins, 6 curved heatpipes, caps, wire clips, 11-blade fan."""
    clear_scene()
    m_fin = make_mat("Cool_Fin", (0.13, 0.14, 0.17, 1), metallic=0.86, roughness=0.30)
    m_top = make_mat("Cool_Top", (0.09, 0.10, 0.12, 1), metallic=0.78, roughness=0.32)
    m_nickel = make_mat("Cool_Nickel", (0.80, 0.82, 0.85, 1), metallic=0.96, roughness=0.16)
    m_copper = make_mat("Cool_Copper", (0.82, 0.48, 0.28, 1), metallic=0.95, roughness=0.22)
    m_frame = make_mat("Cool_Frame", (0.08, 0.09, 0.11, 1), metallic=0.35, roughness=0.48)
    m_blade = make_mat("Cool_Blade", (0.06, 0.065, 0.08, 1), metallic=0.22, roughness=0.42)
    m_hub = make_mat("Cool_Hub", (0.58, 0.60, 0.66, 1), metallic=0.92, roughness=0.20)

    # Copper-base coldplate & aluminum mounting bracket arms
    add_box("Coldplate", (0.065, 0.44, 0.44), (0.032, 0, 0), mat=m_copper, bevel=0.01)
    add_box("MountBar", (0.030, 0.56, 0.08), (0.075, 0, 0.24), mat=m_nickel, bevel=0.004)
    add_box("MountBar2", (0.030, 0.56, 0.08), (0.075, 0, -0.24), mat=m_nickel, bevel=0.004)

    # Dense 24-fin anodized stack
    for i in range(24):
        fx = 0.18 + i * (0.66 / 23)
        add_box(f"Fin_{i}", (0.011, 0.46, 0.68), (fx, 0, 0), mat=m_fin)

    # Anodized brushed top plate + 12 machined nickel heatpipe cap nuts
    add_box("TopCap", (0.036, 0.48, 0.70), (0.86, 0, 0), mat=m_top, bevel=0.016, segs=2)
    for z_off in [-0.23, -0.14, -0.046, 0.046, 0.14, 0.23]:
        add_cyl(f"CapL_{z_off}", 0.022, 0.032, (0.885, -0.125, z_off), rot=(0, math.pi / 2, 0), verts=14, mat=m_nickel)
        add_cyl(f"CapR_{z_off}", 0.022, 0.032, (0.885, 0.125, z_off), rot=(0, math.pi / 2, 0), verts=14, mat=m_nickel)
        add_cyl(f"PipeL_{z_off}", 0.017, 0.80, (0.46, -0.125, z_off), rot=(0, math.pi / 2, 0), verts=10, mat=m_nickel)
        add_cyl(f"PipeR_{z_off}", 0.017, 0.80, (0.46, 0.125, z_off), rot=(0, math.pi / 2, 0), verts=10, mat=m_nickel)

    # Steel wire fan-retention clips
    for zc in (-0.345, 0.345):
        add_box(f"WireClip_{zc}", (0.014, 0.26, 0.014), (0.50, 0.22, zc), mat=m_nickel)

    # Quiet matte 120mm 11-blade PWM fan
    build_axial_fan("CoolerFan0", 0.31, 0.088, (0.52, 0.285, 0), (math.pi / 2, 0, 0), m_frame, m_blade, m_hub, blades=11)

    export_glb("cooler_tower.glb")


def make_ram_ddr5():
    """Detailed anodized DDR5 DIMM stick with machined side grooves, top ridge bar, and gold contact pins."""
    clear_scene()
    m_pcb = make_mat("RAM_PCB", (0.04, 0.05, 0.07, 1), metallic=0.12, roughness=0.52)
    m_alu = make_mat("RAM_Alu", (0.16, 0.18, 0.22, 1), metallic=0.88, roughness=0.28)
    m_trim = make_mat("RAM_Trim", (0.64, 0.67, 0.72, 1), metallic=0.94, roughness=0.20)
    m_accent = make_mat("RAM_Accent", (0.48, 0.40, 0.72, 1), metallic=0.82, roughness=0.26)
    m_gold = make_mat("RAM_Gold", (0.88, 0.70, 0.24, 1), metallic=0.96, roughness=0.20)

    add_box("RAM_PCB", (0.15, 0.022, 0.86), (0.06, 0, 0), mat=m_pcb)
    add_box("RAM_Pins", (0.040, 0.024, 0.82), (-0.015, 0, 0), mat=m_gold)
    add_box("RAM_Shell", (0.25, 0.062, 0.88), (0.155, 0, 0), mat=m_alu, bevel=0.012, segs=2)
    for g in range(3):
        add_box(f"RAM_Rib_{g}", (0.016, 0.070, 0.74), (0.10 + g * 0.052, 0, 0), mat=m_trim, bevel=0.004)
    add_box("RAM_TopEdge", (0.028, 0.052, 0.86), (0.29, 0, 0), mat=m_trim, bevel=0.006, segs=2)
    add_box("RAM_Badge", (0.022, 0.058, 0.24), (0.286, 0, 0.20), mat=m_accent, bevel=0.003)

    export_glb("ram_ddr5.glb")


def make_nvme_ssd():
    """Detailed M.2 2280 NVMe SSD with ribbed graphite heatsink, copper shim, gold key notch, and brass standoff screw."""
    clear_scene()
    m_pcb = make_mat("NVMe_PCB", (0.04, 0.045, 0.06, 1), metallic=0.15, roughness=0.48)
    m_sink = make_mat("NVMe_Sink", (0.15, 0.17, 0.20, 1), metallic=0.88, roughness=0.28)
    m_copper = make_mat("NVMe_Cu", (0.80, 0.48, 0.28, 1), metallic=0.92, roughness=0.26)
    m_gold = make_mat("NVMe_Gold", (0.88, 0.70, 0.24, 1), metallic=0.96, roughness=0.20)
    m_steel = make_mat("NVMe_Screw", (0.78, 0.80, 0.84, 1), metallic=0.95, roughness=0.20)

    add_box("NVMe_PCB", (0.026, 0.74, 0.225), (0, 0, 0), mat=m_pcb)
    add_box("NVMe_Pins", (0.028, 0.058, 0.215), (0, -0.355, 0), mat=m_gold)
    add_box("NVMe_CuShim", (0.014, 0.58, 0.205), (0.018, 0.02, 0), mat=m_copper)
    add_box("NVMe_Base", (0.048, 0.60, 0.215), (0.038, 0.02, 0), mat=m_sink, bevel=0.008)
    for i in range(5):
        add_box(f"NVMe_Rib_{i}", (0.030, 0.56, 0.018), (0.072, 0.02, -0.076 + i * 0.038), mat=m_sink, bevel=0.004)
    add_cyl("NVMe_Screw", 0.024, 0.026, (0.026, 0.36, 0), rot=(0, math.pi / 2, 0), verts=14, mat=m_steel)

    export_glb("nvme_ssd.glb")


def make_cpu_chip():
    """Detailed AM5/LGA-style desktop CPU package: scalloped nickel IHS wings, SMD caps, gold corner arrow."""
    clear_scene()
    m_pcb = make_mat("CPU_PCB", (0.05, 0.22, 0.16, 1), metallic=0.16, roughness=0.42)
    m_ihs = make_mat("CPU_IHS", (0.80, 0.82, 0.85, 1), metallic=0.95, roughness=0.20)
    m_gold = make_mat("CPU_Gold", (0.90, 0.72, 0.24, 1), metallic=0.96, roughness=0.18)
    m_smd = make_mat("CPU_SMD", (0.52, 0.38, 0.22, 1), metallic=0.45, roughness=0.40)

    add_box("CPU_Sub", (0.024, 0.36, 0.36), (0.012, 0, 0), mat=m_pcb, bevel=0.005)
    # Scalloped multi-tab IHS heat spreader (8 side wings!)
    add_box("CPU_IHS_Core", (0.034, 0.25, 0.25), (0.034, 0, 0), mat=m_ihs, bevel=0.014, segs=2)
    for t in (-0.075, 0.075):
        add_box(f"IHS_TabY_{t}", (0.028, 0.31, 0.068), (0.032, 0, t), mat=m_ihs, bevel=0.008)
        add_box(f"IHS_TabZ_{t}", (0.028, 0.068, 0.31), (0.032, t, 0), mat=m_ihs, bevel=0.008)
    add_box("CPU_IHS_Crown", (0.012, 0.20, 0.20), (0.052, 0, 0), mat=m_ihs, bevel=0.006, segs=2)
    # Subtle SMD decoupling cap banks tucked around the scalloped notches
    for sy in (-0.145, 0.145):
        for sz in (-0.04, 0.0, 0.04):
            add_box(f"SMD_{sy}_{sz}", (0.010, 0.016, 0.012), (0.026, sy, sz), mat=m_smd)
    add_box("CPU_AlignArrow", (0.010, 0.034, 0.034), (0.026, -0.15, -0.15), mat=m_gold, bevel=0.002)

    export_glb("cpu_chip.glb")


def make_case_fan():
    """Sculpted 120mm minimalist chassis fan with corner dampers, struts, and 11-blade spinning rotor."""
    clear_scene()
    m_frame = make_mat("CFan_Frame", (0.14, 0.15, 0.18, 1), metallic=0.28, roughness=0.44)
    m_pad = make_mat("CFan_Pad", (0.34, 0.35, 0.42, 1), metallic=0.06, roughness=0.78)
    m_blade = make_mat("CFan_Blade", (0.20, 0.22, 0.27, 1), metallic=0.22, roughness=0.40)
    m_hub = make_mat("CFan_Hub", (0.70, 0.72, 0.78, 1), metallic=0.94, roughness=0.18)

    build_axial_fan("CaseFan0", 0.36, 0.105, (0, 0, 0), (0, 0, 0), m_frame, m_blade, m_hub, blades=11)
    for sx in (-0.30, 0.30):
        for sy in (-0.30, 0.30):
            add_box(f"CFan_Pad_{sx}_{sy}", (0.125, 0.125, 0.12), (sx, sy, 0), mat=m_pad, bevel=0.02)

    export_glb("case_fan.glb")


def make_sata_ssd():
    """Detailed 2.5-inch brushed-graphite SATA SSD with chamfered shell, mounting bosses, and gold SATA connectors."""
    clear_scene()
    m_body = make_mat("SSD_Body", (0.18, 0.20, 0.24, 1), metallic=0.80, roughness=0.30)
    m_band = make_mat("SSD_Band", (0.38, 0.36, 0.48, 1), metallic=0.86, roughness=0.24)
    m_gold = make_mat("SSD_Gold", (0.90, 0.72, 0.24, 1), metallic=0.96, roughness=0.20)
    m_steel = make_mat("SSD_Screw", (0.76, 0.78, 0.82, 1), metallic=0.94, roughness=0.22)

    add_box("SSD_Shell", (0.062, 0.68, 0.46), (0.031, 0, 0), mat=m_body, bevel=0.014, segs=2)
    add_box("SSD_TopBand", (0.014, 0.56, 0.11), (0.064, 0, 0.10), mat=m_band, bevel=0.004)
    for sx in (-0.28, 0.28):
        for sz in (-0.17, 0.17):
            add_cyl(f"SSD_Bolt_{sx}_{sz}", 0.016, 0.010, (0.064, sx, sz), rot=(0, math.pi / 2, 0), verts=10, mat=m_steel)
    add_box("SSD_SATA_Data", (0.022, 0.036, 0.11), (0.016, -0.345, -0.10), mat=m_gold)
    add_box("SSD_SATA_Pwr", (0.022, 0.036, 0.19), (0.016, -0.345, 0.08), mat=m_gold)

    export_glb("sata_ssd.glb")


def make_mb_heatsink():
    """High-detail ATX motherboard assembly: finned VRM shroud, 12-phase chokes/caps, LGA socket ILM, 4× DIMMs,
    armored PCIe slots, rear I/O port tower (USB/RJ45/Wi-Fi/audio), CMOS clip, 24-pin/8-pin/SATA headers."""
    clear_scene()
    m_alu = make_mat("MB_Alu", (0.20, 0.22, 0.27, 1), metallic=0.88, roughness=0.28)
    m_silver = make_mat("MB_Silver", (0.78, 0.80, 0.85, 1), metallic=0.95, roughness=0.18)
    m_slot = make_mat("MB_Slot", (0.07, 0.08, 0.10, 1), metallic=0.25, roughness=0.50)
    m_latch = make_mat("MB_Latch", (0.68, 0.68, 0.74, 1), metallic=0.15, roughness=0.45)
    m_choke = make_mat("MB_Choke", (0.14, 0.15, 0.18, 1), metallic=0.50, roughness=0.48)
    m_gold = make_mat("MB_Gold", (0.90, 0.72, 0.24, 1), metallic=0.96, roughness=0.20)
    m_usb_blue = make_mat("MB_USBBlue", (0.12, 0.44, 0.86, 1), metallic=0.2, roughness=0.35)
    m_usb_red = make_mat("MB_USBRed", (0.78, 0.20, 0.24, 1), metallic=0.2, roughness=0.35)
    m_audio_g = make_mat("MB_AudG", (0.24, 0.72, 0.44, 1), metallic=0.2, roughness=0.4)
    m_audio_p = make_mat("MB_AudP", (0.86, 0.36, 0.56, 1), metallic=0.2, roughness=0.4)
    m_black = make_mat("MB_Black", (0.03, 0.035, 0.045, 1), metallic=0.1, roughness=0.6)

    # NOTE: Blender +Y exports to glTF -Z (REAR of case!). So +Y = REAR, -Y = FRONT!
    # Tall finned rear I/O VRM heatsink shroud along +Y (rear edge)
    add_box("MB_IO_Shroud", (0.22, 0.26, 0.76), (0.11, 0.66, 0.46), mat=m_alu, bevel=0.018, segs=2)
    for k in range(5):
        add_box(f"MB_IO_Fin_{k}", (0.25, 0.020, 0.64), (0.125, 0.56 + k * 0.045, 0.46), mat=m_silver, bevel=0.003)
    # Detailed rear I/O port tower facing +Y (rear exhaust wall)
    for zi, (zpos, pmat) in enumerate([(0.72, m_black), (0.58, m_usb_red), (0.44, m_usb_blue), (0.30, m_usb_blue)]):
        add_box(f"IO_PortShell_{zi}", (0.13, 0.055, 0.10), (0.11, 0.80, zpos), mat=m_silver, bevel=0.004)
        add_box(f"IO_PortIn_{zi}", (0.10, 0.060, 0.065), (0.11, 0.805, zpos), mat=pmat)
    # Gold SMA Wi-Fi antenna jacks + audio 3.5mm color-coded rings
    for gz in (0.20, 0.14):
        add_cyl(f"IO_SMA_{gz}", 0.016, 0.055, (0.08, 0.81, gz), rot=(math.pi / 2, 0, 0), verts=12, mat=m_gold)
    add_cyl("IO_AudG", 0.020, 0.04, (0.13, 0.81, 0.07), rot=(math.pi / 2, 0, 0), verts=12, mat=m_audio_g)
    add_cyl("IO_AudP", 0.020, 0.04, (0.13, 0.81, 0.01), rot=(math.pi / 2, 0, 0), verts=12, mat=m_audio_p)

    # Top VRM heatsink fin block
    add_box("MB_Top_VRM", (0.17, 0.58, 0.16), (0.085, 0.18, 0.78), mat=m_alu, bevel=0.014, segs=2)
    for k in range(7):
        add_box(f"MB_TVRM_Fin_{k}", (0.19, 0.022, 0.14), (0.095, -0.06 + k * 0.08, 0.78), mat=m_silver, bevel=0.002)

    # 12-Phase VRM ferrite choke inductors + solid aluminum capacitors lining CPU socket
    for i in range(6):
        vz = 0.24 + i * 0.078
        add_box(f"VRM_Choke_R_{i}", (0.068, 0.058, 0.058), (0.034, 0.44, vz), mat=m_choke, bevel=0.006)
        add_cyl(f"VRM_Cap_R_{i}", 0.022, 0.066, (0.033, 0.365, vz), rot=(0, math.pi / 2, 0), verts=12, mat=m_silver)
    for i in range(4):
        vy = 0.04 + i * 0.082
        add_box(f"VRM_Choke_T_{i}", (0.068, 0.058, 0.058), (0.034, vy, 0.65), mat=m_choke, bevel=0.006)
        add_cyl(f"VRM_Cap_T_{i}", 0.022, 0.066, (0.033, vy, 0.58), rot=(0, math.pi / 2, 0), verts=12, mat=m_silver)

    # Realistic steel LGA/AM5 CPU socket ILM frame & hinged tension lever (visible when CPU removed!)
    add_box("CPU_SocketBed", (0.024, 0.40, 0.40), (0.012, 0.16, 0.46), mat=m_slot, bevel=0.004)
    add_box("CPU_ILM_Top", (0.032, 0.42, 0.038), (0.016, 0.16, 0.64), mat=m_silver, bevel=0.003)
    add_box("CPU_ILM_Bot", (0.032, 0.42, 0.038), (0.016, 0.16, 0.28), mat=m_silver, bevel=0.003)
    add_box("CPU_ILM_Lever", (0.016, 0.018, 0.36), (0.028, -0.05, 0.46), mat=m_silver)

    # 4× dual-channel DDR5 DIMM sockets with snap latches (front-upper quadrant, -Y)
    for i in range(4):
        dy = -0.22 - i * 0.072
        add_box(f"DIMM_Slot_{i}", (0.046, 0.036, 0.90), (0.023, dy, 0.46), mat=m_slot, bevel=0.004)
        add_box(f"DIMM_LatchT_{i}", (0.058, 0.038, 0.042), (0.029, dy, 0.915), mat=m_latch, bevel=0.003)
        add_box(f"DIMM_LatchB_{i}", (0.058, 0.038, 0.042), (0.029, dy, 0.005), mat=m_latch, bevel=0.003)

    # Armored primary PCIe x16 slot + secondary x16 & x1 slots
    add_box("MB_PCIe_Armor", (0.072, 0.88, 0.072), (0.036, 0.22, -0.34), mat=m_silver, bevel=0.006)
    add_box("MB_PCIe_Inner", (0.076, 0.82, 0.036), (0.038, 0.22, -0.34), mat=m_slot)
    add_box("MB_PCIe_2", (0.054, 0.84, 0.052), (0.027, 0.22, -0.62), mat=m_slot, bevel=0.004)
    add_box("MB_PCIe_x1", (0.050, 0.24, 0.044), (0.025, 0.46, -0.18), mat=m_slot, bevel=0.004)

    # Brushed chipset heatsink block (front-bottom, -Y)
    add_box("MB_Chipset", (0.085, 0.48, 0.42), (0.042, -0.46, -0.56), mat=m_alu, bevel=0.014, segs=2)
    add_box("MB_Chipset_Cap", (0.016, 0.36, 0.075), (0.088, -0.46, -0.44), mat=m_silver, bevel=0.004)
    for k in range(3):
        add_box(f"MB_CS_Rib_{k}", (0.016, 0.42, 0.022), (0.088, -0.46, -0.56 - k * 0.065), mat=m_silver)

    # CR2032 CMOS coin battery in stainless clip
    add_cyl("MB_CMOS_Holder", 0.090, 0.020, (0.010, -0.14, -0.66), rot=(0, math.pi / 2, 0), verts=22, mat=m_slot)
    add_cyl("MB_CMOS", 0.076, 0.026, (0.020, -0.14, -0.66), rot=(0, math.pi / 2, 0), verts=22, mat=m_silver)

    # 24-pin ATX header (front edge -Y), 8+8-pin EPS CPU header (top-rear), 4× right-angle SATA ports
    add_box("HDR_24Pin", (0.065, 0.082, 0.48), (0.032, -0.76, 0.22), mat=m_slot, bevel=0.004)
    add_box("HDR_8Pin", (0.062, 0.22, 0.072), (0.031, 0.42, 0.88), mat=m_slot, bevel=0.004)
    for s in range(4):
        add_box(f"HDR_SATA_{s}", (0.056, 0.072, 0.062), (0.028, -0.76, -0.42 - s * 0.085), mat=m_slot, bevel=0.003)
    # Front-panel gold pin header array
    for px in range(5):
        add_cyl(f"FPanel_{px}", 0.008, 0.042, (0.022, -0.66 + px * 0.028, -0.88), rot=(0, math.pi / 2, 0), verts=8, mat=m_gold)

    export_glb("mb_heatsink.glb")


def make_psu():
    """Detailed matte-charcoal modular ATX PSU: intake grille, IEC C14 inlet + switch, spec plate, multi-rail sockets."""
    clear_scene()
    m_body = make_mat("PSU_Body", (0.12, 0.13, 0.16, 1), metallic=0.72, roughness=0.34)
    m_trim = make_mat("PSU_Trim", (0.36, 0.38, 0.44, 1), metallic=0.84, roughness=0.26)
    m_sock = make_mat("PSU_Sock", (0.03, 0.035, 0.045, 1), metallic=0.12, roughness=0.58)
    m_steel = make_mat("PSU_Steel", (0.72, 0.74, 0.78, 1), metallic=0.94, roughness=0.22)
    m_red = make_mat("PSU_Red", (0.76, 0.20, 0.24, 1), metallic=0.15, roughness=0.45)

    add_box("PSU_Shell", (0.94, 1.08, 0.62), (0, 0, 0), mat=m_body, bevel=0.028, segs=2)
    add_box("PSU_Plate", (0.016, 0.74, 0.30), (0.474, 0, 0.02), mat=m_trim, bevel=0.005)
    add_box("PSU_AccentLine", (0.018, 0.70, 0.036), (0.475, 0, -0.09), mat=m_steel)
    # Recessed top grille bars
    for i in range(6):
        add_box(f"PSU_Grille_{i}", (0.76, 0.022, 0.018), (0, -0.32 + i * 0.125, 0.312), mat=m_trim)
    # Modular socket cluster on front (+Y -> glTF -Z into shroud)
    for r in [-0.14, 0.14]:
        for c in [-0.28, -0.08, 0.12, 0.30]:
            add_box(f"Mod_{r}_{c}", (0.13, 0.038, 0.11), (c, 0.545, r), mat=m_sock, bevel=0.004)
    # Rear IEC C14 AC inlet + rocker switch (-Y)
    add_box("PSU_IEC", (0.18, 0.032, 0.12), (-0.18, -0.545, 0.04), mat=m_sock, bevel=0.004)
    add_box("PSU_Switch", (0.10, 0.034, 0.07), (0.14, -0.545, 0.04), mat=m_red, bevel=0.004)

    export_glb("psu.glb")


def make_monitor_shell():
    """Minimal aluminum studio monitor sized to wrap the recessed 3.24x1.90 IPS cavity."""
    clear_scene()
    m_bezel = make_mat("Mon_Bezel", (0.06, 0.065, 0.075, 1), metallic=0.35, roughness=0.38)
    m_alum = make_mat("Mon_Alum", (0.70, 0.72, 0.76, 1), metallic=0.92, roughness=0.22)

    add_box("Mon_AlumBack", (3.42, 0.085, 2.04), (0, 0.015, 1.78), mat=m_alum, bevel=0.028, segs=3)
    add_box("Mon_FrontBezel", (3.38, 0.028, 2.00), (0, -0.035, 1.78), mat=m_bezel, bevel=0.01, segs=2)
    add_box("Mon_Arm", (0.28, 0.065, 1.48), (0, 0.26, 0.78), rot=(math.radians(-6), 0, 0), mat=m_alum, bevel=0.018, segs=2)
    add_box("Mon_Base", (1.28, 0.80, 0.038), (0, 0.14, 0.019), mat=m_alum, bevel=0.016, segs=2)
    add_box("Mon_Hinge", (0.34, 0.12, 0.24), (0, 0.10, 1.56), mat=m_alum, bevel=0.02, segs=2)

    export_glb("monitor_shell.glb")


def make_keyboard():
    """Minimalist 65% CNC aluminum mechanical keyboard with sculpted individual PBT keycaps."""
    clear_scene()
    m_case = make_mat("KB_Alum", (0.22, 0.24, 0.28, 1), metallic=0.88, roughness=0.26)
    m_plate = make_mat("KB_Plate", (0.08, 0.09, 0.11, 1), metallic=0.55, roughness=0.40)
    m_alpha = make_mat("KB_Alpha", (0.16, 0.18, 0.22, 1), metallic=0.04, roughness=0.66)
    m_mod = make_mat("KB_Mod", (0.10, 0.11, 0.14, 1), metallic=0.04, roughness=0.68)
    m_esc = make_mat("KB_Esc", (0.76, 0.34, 0.18, 1), metallic=0.05, roughness=0.58)

    add_box("KB_Base", (2.52, 0.90, 0.095), (0, 0, 0.055), rot=(math.radians(5), 0, 0), mat=m_case, bevel=0.022, segs=2)
    add_box("KB_Plate", (2.38, 0.78, 0.025), (0, 0, 0.10), rot=(math.radians(5), 0, 0), mat=m_plate)

    row_defs = [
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
            add_box(f"Key_{y_loc:.2f}_{ki}", (kw - 0.018, 0.122, 0.055), loc=(cx + kw / 2, y_loc, z_row), rot=(tilt, 0, 0), mat=kmat, bevel=0.012, segs=1)
            cx += kw

    export_glb("keyboard.glb")


def make_mouse():
    """Sculpted minimalist wireless ergonomic mouse with split click paddles & aluminum scroll wheel."""
    clear_scene()
    m_shell = make_mat("Mouse_Shell", (0.14, 0.15, 0.18, 1), metallic=0.12, roughness=0.48)
    m_wheel = make_mat("Mouse_Wheel", (0.68, 0.70, 0.75, 1), metallic=0.92, roughness=0.20)
    m_seam = make_mat("Mouse_Seam", (0.04, 0.045, 0.055, 1), metallic=0.2, roughness=0.6)

    bpy.ops.mesh.primitive_uv_sphere_add(segments=24, ring_count=16, radius=0.34, location=(0, 0, 0.04))
    body = bpy.context.active_object
    body.name = "Mouse_Body"
    body.scale = (0.92, 1.54, 0.56)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    bm = bmesh.new()
    bm.from_mesh(body.data)
    for v in bm.verts:
        if v.co.z < 0.0:
            v.co.z = 0.0
        if v.co.y < 0:
            v.co.z *= 0.86
    bm.to_mesh(body.data)
    bm.free()
    for p in body.data.polygons:
        p.use_smooth = True
    body.data.materials.append(m_shell)

    add_box("Mouse_Seam", (0.012, 0.42, 0.06), (0, -0.22, 0.16), mat=m_seam)
    add_cyl("Mouse_Wheel", 0.045, 0.048, (0, -0.25, 0.18), rot=(0, math.pi / 2, 0), verts=22, mat=m_wheel, bevel=0.008)

    export_glb("mouse.glb")


def make_router_wifi6e():
    """Minimalist matte studio mesh gateway."""
    clear_scene()
    m_body = make_mat("GW_Body", (0.88, 0.87, 0.90, 1), metallic=0.08, roughness=0.44)
    m_top = make_mat("GW_Top", (0.80, 0.79, 0.84, 1), metallic=0.22, roughness=0.36)
    m_port = make_mat("GW_Port", (0.12, 0.13, 0.15, 1), metallic=0.3, roughness=0.55)
    m_led = make_mat("GW_LED", (0.28, 0.78, 0.54, 1), metallic=0.1, roughness=0.2,
                     emission=(0.28, 0.78, 0.54, 1), emission_strength=1.4)

    add_box("GW_Shell", (0.82, 0.54, 0.34), (0, 0, 0.17), mat=m_body, bevel=0.075, segs=3)
    add_box("GW_TopInset", (0.68, 0.40, 0.02), (0, 0, 0.34), mat=m_top, bevel=0.01, segs=2)
    add_cyl("GW_StatusLED", 0.018, 0.015, (0, -0.272, 0.17), rot=(math.pi / 2, 0, 0), verts=14, mat=m_led)
    for i, px in enumerate([-0.18, -0.06, 0.06, 0.18]):
        add_box(f"GW_RJ45_{i}", (0.07, 0.025, 0.055), (px, 0.27, 0.09), mat=m_port)

    export_glb("router_wifi6e.glb")


if __name__ == "__main__":
    print(f"[Blender] Output directory: {OUT_DIR}")
    make_gpu_rtx()
    make_cooler_tower()
    make_ram_ddr5()
    make_nvme_ssd()
    make_cpu_chip()
    make_case_fan()
    make_sata_ssd()
    make_mb_heatsink()
    make_psu()
    make_monitor_shell()
    make_keyboard()
    make_mouse()
    make_router_wifi6e()
    print("[Blender] All 13 high-detail industrial Blender 4.0 GLB models exported!")
