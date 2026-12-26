"""
IsoBox Workbench — Industrial-Design Showcase Blender 4.0 Asset Generator
Exports 13 sculpted, bevel-finished, UV-textured PC hardware & desk peripheral
GLB models with packed high-res PBR decals, curved airfoil 11-blade fans,
Bézier-swept copper heatpipes, and Subsurf ergonomic peripherals.

Run:
    python3 tools/blender/generate_textures.py
    blender --background --python-exit-code 1 --python tools/blender/generate_workshop_models.py
"""
import math
import os
import bpy
import bmesh
from mathutils import Matrix, Vector

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
TEX_CACHE = os.path.join(SCRIPT_DIR, "tex_cache")
OUT_DIR = os.path.abspath(
    os.path.join(SCRIPT_DIR, "..", "..", "app", "src", "main", "assets", "workshop", "models")
)
os.makedirs(OUT_DIR, exist_ok=True)


def clear_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def make_mat(name, base_color=(0.2, 0.2, 0.2, 1.0), metallic=0.0, roughness=0.5,
             emission=None, emission_strength=0.0, alpha=1.0):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = base_color
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness
    if alpha < 1.0:
        bsdf.inputs["Alpha"].default_value = alpha
        mat.blend_method = "BLEND"
    if emission is not None and emission_strength > 0:
        bsdf.inputs["Emission Color"].default_value = emission
        bsdf.inputs["Emission Strength"].default_value = emission_strength
    return mat


def make_tex_mat(name, filename, metallic=0.25, roughness=0.40, emission_strength=0.0):
    path = os.path.join(TEX_CACHE, filename)
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    tex = nt.nodes.new("ShaderNodeTexImage")
    img = bpy.data.images.load(path, check_existing=True)
    img.pack()
    tex.image = img
    tex.interpolation = "Linear"
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness
    if emission_strength > 0:
        nt.links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = emission_strength
    return mat


def set_smooth(obj):
    for p in obj.data.polygons:
        p.use_smooth = True


def add_bevel(obj, width=0.015, segments=2, angle_deg=32):
    mod = obj.modifiers.new(name="Bevel", type="BEVEL")
    mod.width = width
    mod.segments = segments
    mod.limit_method = "ANGLE"
    mod.angle_limit = math.radians(angle_deg)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.modifier_apply(modifier=mod.name)
    set_smooth(obj)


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
    set_smooth(obj)
    if mat:
        obj.data.materials.append(mat)
    return obj


def add_uv_plate(name, p_bl, p_br, p_tr, p_tl, mat, u0=0.0, v0=0.0, u1=1.0, v1=1.0):
    """Creates a single precision quad with exact CCW winding & explicit UV bounds."""
    bm = bmesh.new()
    uv_layer = bm.loops.layers.uv.new("UVMap")
    v_bl = bm.verts.new(p_bl)
    v_br = bm.verts.new(p_br)
    v_tr = bm.verts.new(p_tr)
    v_tl = bm.verts.new(p_tl)
    f = bm.faces.new((v_bl, v_br, v_tr, v_tl))
    uvs = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
    for loop, uv in zip(f.loops, uvs):
        loop[uv_layer].uv = uv
    mesh = bpy.data.meshes.new(f"{name}_Mesh")
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(mat)
    return obj


def add_curve_tube(name, points, radius=0.018, mat=None, res_u=8, bevel_res=2, smooth_bezier=True):
    """Builds a smooth swept 3D pipe/heatpipe/wire from control points."""
    curve_data = bpy.data.curves.new(name=f"{name}_Curve", type="CURVE")
    curve_data.dimensions = "3D"
    curve_data.resolution_u = min(res_u, 10)
    curve_data.bevel_depth = radius
    curve_data.bevel_resolution = min(bevel_res, 2)
    curve_data.use_fill_caps = True

    spline = curve_data.splines.new("NURBS" if smooth_bezier else "POLY")
    spline.points.add(len(points) - 1)
    for i, pt in enumerate(points):
        spline.points[i].co = (pt[0], pt[1], pt[2], 1.0)
    if smooth_bezier:
        spline.use_endpoint_u = True
        spline.order_u = min(4, len(points))

    curve_obj = bpy.data.objects.new(name, curve_data)
    bpy.context.collection.objects.link(curve_obj)
    bpy.ops.object.select_all(action="DESELECT")
    curve_obj.select_set(True)
    bpy.context.view_layer.objects.active = curve_obj
    bpy.ops.object.convert(target="MESH")
    mesh_obj = bpy.context.active_object
    mesh_obj.name = name
    set_smooth(mesh_obj)
    if mat:
        mesh_obj.data.materials.append(mat)
    return mesh_obj


def add_curved_airfoil_blade(bm, hub_r, tip_r, depth, blade_angle, root_pitch_deg=44, tip_pitch_deg=24, sweep_rad=0.42):
    """Builds a single lofted curved airfoil fan blade with twist, sweep, camber, and rounded tip."""
    stations = 4
    chord_pts = 3  # thin curved airfoil cross-section
    rings = []
    for s_i in range(stations):
        t = s_i / (stations - 1)
        r = hub_r + (tip_r - hub_r) * t
        # Taper chord gracefully toward root & tip (rounded swept profile)
        chord = tip_r * (0.26 + 0.16 * math.sin(t * math.pi * 0.85)) * (0.86 if s_i == stations - 1 else 1.0)
        thick = depth * (0.075 - 0.032 * t)
        pitch = math.radians(root_pitch_deg + (tip_pitch_deg - root_pitch_deg) * t)
        # Forward scimitar sweep arc
        ang = blade_angle + sweep_rad * (t ** 1.45)
        ca, sa = math.cos(ang), math.sin(ang)
        rad_v = Vector((ca, sa, 0.0))
        tan_v = Vector((-sa, ca, 0.0))
        up_v = Vector((0.0, 0.0, 1.0))

        c_dir = tan_v * math.cos(pitch) + up_v * math.sin(pitch)
        n_dir = -tan_v * math.sin(pitch) + up_v * math.cos(pitch)
        center = rad_v * r

        ring = []
        for c_i in range(chord_pts):
            u = (c_i / (chord_pts - 1)) - 0.5
            camber = 0.05 * chord * (1.0 - (2.0 * u) ** 2)
            half_t = thick * (0.35 + 0.65 * math.sin((c_i / (chord_pts - 1)) * math.pi))
            p = center + c_dir * (u * chord) + n_dir * (camber + half_t * 0.5)
            ring.append(bm.verts.new(p))
        for c_i in range(chord_pts - 1, -1, -1):
            u = (c_i / (chord_pts - 1)) - 0.5
            camber = 0.05 * chord * (1.0 - (2.0 * u) ** 2)
            half_t = thick * (0.35 + 0.65 * math.sin((c_i / (chord_pts - 1)) * math.pi))
            p = center + c_dir * (u * chord) + n_dir * (camber - half_t * 0.5)
            ring.append(bm.verts.new(p))
        rings.append(ring)

    n = len(rings[0])
    for s_i in range(stations - 1):
        r0, r1 = rings[s_i], rings[s_i + 1]
        for j in range(n):
            jn = (j + 1) % n
            bm.faces.new((r0[j], r0[jn], r1[jn], r1[j]))
    bm.faces.new(rings[-1])
    bm.faces.new(list(reversed(rings[0])))


def build_axial_fan(prefix, radius, depth, loc, rot_euler, frame_mat, blade_mat, hub_mat,
                    blades=11, add_square_frame=False, pad_mat=None):
    """Builds a precision axial fan: bellmouth ring (optional square frame w/ damper pads),
    4 curved rear stator struts, brushed spinner hub, and true twisted curved airfoil blades."""
    parent = bpy.data.objects.new(prefix, None)
    bpy.context.collection.objects.link(parent)
    parent.location = loc
    parent.rotation_euler = rot_euler

    bm = bmesh.new()
    segs = 28
    r_out = radius
    r_in = radius * 0.875
    r_flare = radius * 0.915
    h = depth * 0.5
    profile = [
        (r_flare, -h),
        (r_out, -h),
        (r_out, h),
        (r_flare, h),
        (r_in, h * 0.62),
        (r_in, -h * 0.62),
    ]
    ring_verts = []
    for i in range(segs):
        a = 2 * math.pi * i / segs
        ca, sa = math.cos(a), math.sin(a)
        ring_verts.append([bm.verts.new((ca * pr, sa * pr, pz)) for pr, pz in profile])
    np_len = len(profile)
    for i in range(segs):
        ra = ring_verts[i]
        rb = ring_verts[(i + 1) % segs]
        for j in range(np_len):
            jn = (j + 1) % np_len
            bm.faces.new((ra[j], ra[jn], rb[jn], rb[j]))
    mesh = bpy.data.meshes.new(f"{prefix}_RingMesh")
    bm.to_mesh(mesh)
    bm.free()
    ring_obj = bpy.data.objects.new(f"{prefix}_Ring", mesh)
    bpy.context.collection.objects.link(ring_obj)
    ring_obj.data.materials.append(frame_mat)
    set_smooth(ring_obj)
    ring_obj.parent = parent

    if add_square_frame:
        cr = radius * 0.84
        for idx, (sx, sy) in enumerate([(-cr, -cr), (cr, -cr), (-cr, cr), (cr, cr)]):
            ear = add_box(f"{prefix}_Ear_{idx}", (radius * 0.36, radius * 0.36, depth * 0.92),
                          (sx * 0.88, sy * 0.88, 0), mat=frame_mat, bevel=radius * 0.06, segs=1)
            ear.parent = parent
            if pad_mat:
                pad = add_box(f"{prefix}_Pad_{idx}", (radius * 0.25, radius * 0.25, depth * 1.04),
                              (sx * 0.96, sy * 0.96, 0), mat=pad_mat, bevel=radius * 0.04, segs=1)
                pad.parent = parent

    for i in range(4):
        a0 = i * (math.pi / 2) + math.pi / 4
        pts = [
            (math.cos(a0) * radius * 0.22, math.sin(a0) * radius * 0.22, -h * 0.72),
            (math.cos(a0 + 0.14) * radius * 0.56, math.sin(a0 + 0.14) * radius * 0.56, -h * 0.72),
            (math.cos(a0 + 0.20) * radius * 0.89, math.sin(a0 + 0.20) * radius * 0.89, -h * 0.72),
        ]
        strut = add_curve_tube(f"{prefix}_Strut_{i}", pts, radius=depth * 0.09, mat=frame_mat, res_u=5, bevel_res=2)
        strut.parent = parent

    # Spinning rotor group (contract name: FanRotor_*)
    rotor = bpy.data.objects.new(f"FanRotor_{prefix}", None)
    bpy.context.collection.objects.link(rotor)
    rotor.parent = parent

    hub = add_cyl(f"{prefix}_Hub", radius * 0.285, depth * 0.76, (0, 0, 0), verts=28, mat=blade_mat, bevel=depth * 0.04)
    hub.parent = rotor
    hub_cap = add_cyl(f"{prefix}_HubCap", radius * 0.21, depth * 0.16, (0, 0, depth * 0.34), verts=28, mat=hub_mat, bevel=depth * 0.03)
    hub_cap.parent = rotor

    # Single merged bmesh for all 11 curved airfoil blades (fast, tiny GLB!)
    bm_b = bmesh.new()
    for i in range(blades):
        add_curved_airfoil_blade(bm_b, radius * 0.26, radius * 0.85, depth, 2 * math.pi * i / blades)
    mesh_b = bpy.data.meshes.new(f"{prefix}_BladesMesh")
    bm_b.to_mesh(mesh_b)
    bm_b.free()
    bmesh_recalc = bmesh.new()
    bmesh_recalc.from_mesh(mesh_b)
    bmesh.ops.recalc_face_normals(bmesh_recalc, faces=bmesh_recalc.faces)
    bmesh_recalc.to_mesh(mesh_b)
    bmesh_recalc.free()
    blades_obj = bpy.data.objects.new(f"{prefix}_Blades", mesh_b)
    bpy.context.collection.objects.link(blades_obj)
    blades_obj.data.materials.append(blade_mat)
    set_smooth(blades_obj)
    blades_obj.parent = rotor

    return parent


def batch_static_by_material():
    """Joins un-animated root-level static meshes sharing the same material tuple to cut WebGL draw calls ~6x."""
    protected = {"GPU_PCIe"}
    # Protect any object named FanRotor_* or descended from FanRotor_*
    def is_protected(obj):
        cur = obj
        while cur is not None:
            if cur.name in protected or cur.name.startswith("FanRotor_"):
                return True
            cur = cur.parent
        return False

    # Group non-protected mesh objects that are either unparented or under static non-rotor fan frames
    groups = {}
    for obj in list(bpy.data.objects):
        if obj.type != "MESH" or is_protected(obj):
            continue
        # Only batch root-level static meshes (parent is None) so fan frame rotations stay exact
        if obj.parent is not None:
            continue
        if len(obj.data.materials) == 0:
            continue
        mat_key = tuple(m.name if m else "" for m in obj.data.materials)
        groups.setdefault(mat_key, []).append(obj)

    for mat_key, objs in groups.items():
        if len(objs) < 2:
            continue
        bpy.ops.object.select_all(action="DESELECT")
        for o in objs:
            o.select_set(True)
        bpy.context.view_layer.objects.active = objs[0]
        bpy.ops.object.join()
        objs[0].name = f"Batch_{mat_key[0]}"


def export_glb(filename):
    batch_static_by_material()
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
    """Sculpted Founders/ProArt-inspired RTX GPU: hourglass titanium-gunmetal unibody,
    42 dark anodized vapor-chamber fins, 4 Bézier-curved copper heatpipes, textured flow-through
    backplate w/ Torx screws, GLASS-FACING recessed 12VHPWR socket + LED badge, dual-slot
    perforated stainless rear I/O bracket w/ DP/HDMI, twin curved 11-blade axial fans."""
    clear_scene()
    m_body = make_mat("GPU_Gunmetal", (0.11, 0.12, 0.14, 1), metallic=0.80, roughness=0.32)
    m_trim = make_mat("GPU_Titanium", (0.46, 0.48, 0.52, 1), metallic=0.92, roughness=0.25)
    m_fin = make_mat("GPU_Fins", (0.09, 0.10, 0.12, 1), metallic=0.90, roughness=0.27)
    m_copper = make_mat("GPU_Copper", (0.82, 0.46, 0.25, 1), metallic=0.96, roughness=0.20)
    m_gold = make_mat("GPU_Gold", (0.90, 0.72, 0.22, 1), metallic=0.96, roughness=0.18)
    m_blade = make_mat("GPU_Blade", (0.055, 0.06, 0.07, 1), metallic=0.22, roughness=0.40)
    m_hub = make_mat("GPU_Hub", (0.72, 0.74, 0.78, 1), metallic=0.95, roughness=0.16)
    m_steel = make_mat("GPU_Steel", (0.74, 0.76, 0.80, 1), metallic=0.95, roughness=0.22)
    m_black = make_mat("GPU_Port", (0.025, 0.028, 0.035, 1), metallic=0.10, roughness=0.58)
    m_backplate = make_tex_mat("GPU_BackplateMat", "gpu_backplate.png", metallic=0.38, roughness=0.48)
    m_led = make_mat("GPU_WhiteLED", (0.95, 0.93, 1.0, 1), metallic=0.05, roughness=0.2,
                     emission=(0.86, 0.82, 1.0, 1), emission_strength=1.8)

    # Hourglass sculpted unibody outer frame (top/bot perimeter rails + waist X-bridge + beveled end cap)
    add_box("GPU_FrameTop", (0.76, 1.94, 0.044), (0, 0, 0.138), mat=m_trim, bevel=0.018, segs=3)
    add_box("GPU_FrameBot", (0.76, 1.94, 0.044), (0, 0, -0.128), mat=m_trim, bevel=0.018, segs=3)
    add_box("GPU_EndCapFront", (0.76, 0.085, 0.302), (0, 0.935, 0.005), mat=m_trim, bevel=0.024, segs=3)
    # Recessed dark end accent insert on front nose
    add_box("GPU_EndNoseInset", (0.58, 0.022, 0.20), (0, 0.972, 0.005), mat=m_body, bevel=0.008, segs=2)

    # Hourglass diagonal cross-braces on visible glass-facing (-X -> +X_case after rot.y=PI) & MB side (+X)
    add_box("GPU_MidBridge", (0.785, 0.115, 0.295), (0, -0.02, 0.005), mat=m_trim, bevel=0.018, segs=2)
    add_box("GPU_BridgeBand", (0.018, 0.075, 0.22), (-0.394, -0.02, 0.005), mat=m_body, bevel=0.004)
    # Slim outer chamfered side frame lips catching rim specular highlights
    for z_lip in (-0.112, 0.122):
        add_box(f"GPU_SideLip_{z_lip}", (0.022, 1.88, 0.022), (-0.376, 0.0, z_lip), mat=m_trim, bevel=0.007, segs=2)
        add_box(f"GPU_MBLip_{z_lip}", (0.022, 1.88, 0.022), (0.376, 0.0, z_lip), mat=m_trim, bevel=0.007, segs=2)

    # Multi-piece textured anodized gunmetal backplate (+Z top face)
    add_box("GPU_BackplateBase", (0.72, 1.86, 0.022), (0, -0.015, 0.158), mat=m_body, bevel=0.008, segs=2)
    # Exact UV-mapped backplate decal (CCW winding -> normal +Z UP; text reads left-to-right from glass side!)
    add_uv_plate(
        "GPU_BackplateDecal",
        (-0.345, 0.895, 0.171),   # BL (near camera, left/+Z_case)
        (-0.345, -0.925, 0.171),  # BR (near camera, right/-Z_case)
        (0.345, -0.925, 0.171),   # TR (far MB side, right/-Z_case)
        (0.345, 0.895, 0.171),    # TL (far MB side, left/+Z_case)
        m_backplate,
    )
    # 8 countersunk machined hex screws on backplate corners
    for sx in (-0.295, 0.295):
        for sy in (-0.82, -0.08, 0.16, 0.80):
            add_cyl(f"BP_Screw_{sx}_{sy}", 0.017, 0.012, (sx, sy, 0.172), verts=6, mat=m_steel, bevel=0.002)

    # Dense 42-fin dark anodized vapor-chamber stack (single merged bmesh for crisp perf!)
    bm_f = bmesh.new()
    for i in range(42):
        fy = -0.88 + i * (1.76 / 41)
        if abs(fy + 0.02) < 0.055:
            continue
        mat_xform = Matrix.Translation((0.0, fy, 0.005)) @ Matrix.Diagonal((0.70, 0.011, 0.205, 1.0))
        bmesh.ops.create_cube(bm_f, size=1.0, matrix=mat_xform)
    mesh_f = bpy.data.meshes.new("GPU_FinsMesh")
    bm_f.to_mesh(mesh_f)
    bm_f.free()
    fins_obj = bpy.data.objects.new("GPU_FinStack", mesh_f)
    bpy.context.collection.objects.link(fins_obj)
    fins_obj.data.materials.append(m_fin)

    # 4 smooth Bézier-curved sintered copper heatpipes wrapping along fin banks & looping at front end!
    pipe_loops = [
        [(-0.29, -0.86, -0.045), (-0.29, 0.0, -0.055), (-0.30, 0.82, -0.030), (-0.18, 0.905, 0.020), (-0.08, 0.82, 0.040), (-0.08, -0.86, 0.030)],
        [(-0.34, -0.86, 0.035), (-0.345, -0.02, 0.042), (-0.34, 0.78, 0.028), (-0.22, 0.885, 0.008)],
        [(0.12, -0.86, -0.038), (0.12, 0.0, -0.045), (0.14, 0.82, -0.020), (0.24, 0.900, 0.025), (0.29, 0.82, 0.038), (0.29, -0.86, 0.028)],
        [(-0.33, 0.20, -0.078), (-0.342, 0.56, -0.068), (-0.26, 0.86, -0.040)],
    ]
    for idx, pts in enumerate(pipe_loops):
        add_curve_tube(f"GPU_CopperPipe_{idx}", pts, radius=0.017, mat=m_copper, res_u=14, bevel_res=5)

    # NOTE: Because scene3d.js applies gpu.rotation.y = Math.PI, Blender -X faces the OPEN GLASS SIDE (+X_case)!
    # Subtle illuminated white-lavender side badge bar on glass-facing (-X) edge of frame
    add_box("GPU_SideBadgeFrame", (0.018, 0.50, 0.044), (-0.380, -0.44, 0.136), mat=m_black, bevel=0.004)
    add_box("GPU_SideBadge", (0.018, 0.44, 0.024), (-0.386, -0.44, 0.136), mat=m_led, bevel=0.004)

    # Recessed 12VHPWR 16-pin angled connector on GLASS-FACING (-X) side at by=+0.45 -> case z=0.00!
    add_box("GPU_PwrRim", (0.032, 0.215, 0.095), (-0.378, 0.45, -0.055), mat=m_trim, bevel=0.009, segs=2)
    add_box("GPU_PwrSocket", (0.052, 0.185, 0.070), (-0.385, 0.45, -0.055), mat=m_black, bevel=0.006, segs=2)
    for r in (-0.015, 0.015):
        for p in range(6):
            add_box(f"PwrPin_{r}_{p}", (0.018, 0.011, 0.011), (-0.408, 0.385 + p * 0.026, -0.055 + r), mat=m_gold)
    for s in range(4):
        add_box(f"SensePin_{s}", (0.014, 0.008, 0.008), (-0.406, 0.41 + s * 0.024, -0.088), mat=m_gold)

    # Dual-slot vented stainless rear PCIe I/O bracket + 3× DisplayPort + 1× HDMI + perforated slots
    add_box("GPU_IOBracket", (0.80, 0.026, 0.43), (0, -0.978, 0.0), mat=m_steel, bevel=0.006, segs=2)
    add_box("GPU_IOFlange", (0.80, 0.09, 0.026), (0, -0.935, 0.205), mat=m_steel, bevel=0.005)
    for k, px in enumerate([-0.24, -0.08, 0.08, 0.24]):
        add_box(f"PortShell_{k}", (0.108, 0.026, 0.044), (px, -0.996, 0.075), mat=m_steel, bevel=0.004)
        add_box(f"Port_{k}", (0.086, 0.028, 0.024), (px, -1.000, 0.075), mat=m_black)
        add_box(f"PortTongue_{k}", (0.070, 0.020, 0.006), (px, -0.998, 0.072), mat=m_gold)
    for row in range(3):
        for col in range(6):
            add_box(f"IOVent_{row}_{col}", (0.082, 0.032, 0.022), (-0.275 + col * 0.11, -0.978, -0.03 - row * 0.056), mat=m_black)

    # Gold PCIe x16 edge connector on MOTHERBOARD (+X) side (hidden in scene3d.js per contract!)
    add_box("GPU_PCIe", (0.068, 0.88, 0.024), (0.40, -0.32, 0.015), mat=m_gold, bevel=0.003)

    # Twin true curved airfoil 11-blade axial fans underneath (facing down -Z)
    for i, fy in enumerate([-0.48, 0.45]):
        build_axial_fan(f"GPUFan{i}", 0.295, 0.056, (0.0, fy, -0.142), (0, 0, 0),
                        m_body, m_blade, m_hub, blades=11, add_square_frame=False)

    export_glb("gpu_rtx.glb")


def make_cooler_tower():
    """DeepCool AK620 / Noctua Chromax inspired dual-tower heatsink:
    stepped chevron-notched fin matrix, machined copper coldplate, 6 true U-loop copper/nickel
    heatpipes, magnetic top cover plate (cooler_top.png) w/ 12 domed hex caps, curved wire clips,
    and true curved airfoil 11-blade 120mm PWM fan w/ rubber damper pads."""
    clear_scene()
    m_fin = make_mat("Cool_Fin", (0.12, 0.13, 0.16, 1), metallic=0.88, roughness=0.28)
    m_fin_edge = make_mat("Cool_FinEdge", (0.28, 0.30, 0.36, 1), metallic=0.92, roughness=0.22)
    m_top = make_mat("Cool_Top", (0.08, 0.09, 0.11, 1), metallic=0.76, roughness=0.30)
    m_top_tex = make_tex_mat("Cool_TopDecal", "cooler_top.png", metallic=0.74, roughness=0.28)
    m_nickel = make_mat("Cool_Nickel", (0.80, 0.82, 0.86, 1), metallic=0.96, roughness=0.16)
    m_copper = make_mat("Cool_Copper", (0.82, 0.47, 0.26, 1), metallic=0.96, roughness=0.20)
    m_frame = make_mat("Cool_Frame", (0.075, 0.08, 0.10, 1), metallic=0.25, roughness=0.46)
    m_pad = make_mat("Cool_Pad", (0.26, 0.27, 0.32, 1), metallic=0.04, roughness=0.82)
    m_blade = make_mat("Cool_Blade", (0.055, 0.06, 0.075, 1), metallic=0.20, roughness=0.40)
    m_hub = make_mat("Cool_Hub", (0.68, 0.70, 0.76, 1), metallic=0.94, roughness=0.18)

    # Machined copper coldplate base + stepped brushed mounting crossbars & spring thumbscrews
    add_box("Coldplate", (0.068, 0.44, 0.44), (0.034, 0, 0), mat=m_copper, bevel=0.012, segs=2)
    add_box("ColdplateCap", (0.048, 0.38, 0.36), (0.088, 0, 0), mat=m_fin, bevel=0.010, segs=2)
    for z_bar in (-0.25, 0.25):
        add_box(f"MountBar_{z_bar}", (0.028, 0.56, 0.072), (0.078, 0, z_bar), mat=m_nickel, bevel=0.005)
        add_cyl(f"MountScrew_{z_bar}", 0.026, 0.062, (0.105, 0, z_bar), rot=(0, math.pi / 2, 0), verts=14, mat=m_nickel, bevel=0.004)

    # Dense 26-fin stepped anodized stack with subtle chevron-notched aerodynamic front edge!
    bm_f = bmesh.new()
    for i in range(26):
        fx = 0.185 + i * (0.64 / 25)
        # Central fin bank slightly recessed vs outer trim fins for architectural matrix look
        w_y = 0.46 if i % 2 == 0 else 0.448
        mat_xform = Matrix.Translation((fx, 0.0, 0.0)) @ Matrix.Diagonal((0.0105, w_y, 0.68, 1.0))
        bmesh.ops.create_cube(bm_f, size=1.0, matrix=mat_xform)
    mesh_f = bpy.data.meshes.new("Cooler_FinsMesh")
    bm_f.to_mesh(mesh_f)
    bm_f.free()
    fins_obj = bpy.data.objects.new("Cooler_FinStack", mesh_f)
    bpy.context.collection.objects.link(fins_obj)
    fins_obj.data.materials.append(m_fin)

    # Side chamfered fin-edge accent strips catching specular light
    for sy in (-0.232, 0.232):
        add_box(f"FinTrim_{sy}", (0.65, 0.008, 0.022), (0.505, sy, -0.33), mat=m_fin_edge)
        add_box(f"FinTrimT_{sy}", (0.65, 0.008, 0.022), (0.505, sy, 0.33), mat=m_fin_edge)

    # 6 true curved U-loop heatpipes emerging from copper coldplate and rising straight up through both fin banks!
    for idx, z_off in enumerate([-0.23, -0.14, -0.046, 0.046, 0.14, 0.23]):
        # Lower copper curve exiting coldplate cleanly to both -Y and +Y heatpipe columns
        u_pts = [
            (0.84, -0.125, z_off),
            (0.32, -0.125, z_off),
            (0.11, -0.105, z_off * 0.72),
            (0.068, 0.0, z_off * 0.52),
            (0.11, 0.105, z_off * 0.72),
            (0.32, 0.125, z_off),
            (0.84, 0.125, z_off),
        ]
        add_curve_tube(f"Cooler_HP_{idx}", u_pts, radius=0.0175, mat=m_copper, res_u=16, bevel_res=5)

    # Brushed anodized magnetic top cover plate + exact UV decal (`cooler_top.png`) + 12 domed hex caps
    add_box("TopCap", (0.042, 0.48, 0.70), (0.858, 0, 0), mat=m_top, bevel=0.018, segs=3)
    add_uv_plate(
        "TopCapDecal",
        (0.8805, 0.232, -0.342),   # BL
        (0.8805, 0.232, 0.342),    # BR
        (0.8805, -0.232, 0.342),   # TR
        (0.8805, -0.232, -0.342),  # TL
        m_top_tex,
    )
    for z_off in [-0.23, -0.14, -0.046, 0.046, 0.14, 0.23]:
        for y_off in (-0.125, 0.125):
            add_cyl(f"CapBase_{z_off}_{y_off}", 0.025, 0.018, (0.886, y_off, z_off),
                    rot=(0, math.pi / 2, 0), verts=6, mat=m_nickel, bevel=0.004)
            add_cyl(f"CapDome_{z_off}_{y_off}", 0.018, 0.024, (0.896, y_off, z_off),
                    rot=(0, math.pi / 2, 0), verts=16, mat=m_nickel, bevel=0.006)

    # Curved steel wire fan-retention clips hooking cleanly into the fin notches
    for zc in (-0.342, 0.342):
        clip_pts = [
            (0.42, 0.228, zc),
            (0.42, 0.255, zc * 0.96),
            (0.51, 0.292, zc * 0.94),
            (0.59, 0.292, zc * 0.94),
            (0.61, 0.228, zc),
        ]
        add_curve_tube(f"WireClip_{zc}", clip_pts, radius=0.0085, mat=m_nickel, res_u=10, bevel_res=4)

    # Quiet matte 120mm true curved airfoil 11-blade PWM fan w/ beveled square frame & corner damper pads
    build_axial_fan("CoolerFan0", 0.305, 0.088, (0.515, 0.290, 0), (math.pi / 2, 0, 0),
                    m_frame, m_blade, m_hub, blades=11, add_square_frame=True, pad_mat=m_pad)

    export_glb("cooler_tower.glb")


def make_ram_ddr5():
    """Sculpted angular Dominator/Flare-inspired DDR5 DIMM stick with chamfered heatspreader,
    ram_label.png side branding, frosted translucent top diffuser ridge, & notched gold fingers."""
    clear_scene()
    m_pcb = make_mat("RAM_PCB", (0.04, 0.045, 0.06, 1), metallic=0.14, roughness=0.52)
    m_alu = make_mat("RAM_Alu", (0.14, 0.15, 0.19, 1), metallic=0.88, roughness=0.26)
    m_trim = make_mat("RAM_Trim", (0.46, 0.48, 0.54, 1), metallic=0.92, roughness=0.22)
    m_diff = make_mat("RAM_Diffuser", (0.86, 0.82, 0.96, 1), metallic=0.05, roughness=0.26,
                      emission=(0.68, 0.60, 0.96, 1), emission_strength=0.45)
    m_gold = make_mat("RAM_Gold", (0.90, 0.72, 0.22, 1), metallic=0.96, roughness=0.18)
    m_label = make_tex_mat("RAM_LabelMat", "ram_label.png", metallic=0.72, roughness=0.30)

    add_box("RAM_PCB", (0.14, 0.018, 0.86), (0.06, 0, 0), mat=m_pcb)
    # Notched gold DDR5 contact fingers (two banks separated by key notch)
    add_box("RAM_Pins_A", (0.042, 0.022, 0.39), (-0.015, 0, -0.22), mat=m_gold)
    add_box("RAM_Pins_B", (0.042, 0.022, 0.39), (-0.015, 0, 0.22), mat=m_gold)

    # Sculpted chamfered anodized heatspreader body
    add_box("RAM_Shell", (0.235, 0.056, 0.88), (0.150, 0, 0), mat=m_alu, bevel=0.013, segs=2)
    # Angled brushed diagonal heatspreader relief ribs on outer edge
    for g in (-0.34, -0.18, 0.18, 0.34):
        add_box(f"RAM_Rib_{g}", (0.045, 0.066, 0.018), (0.245, 0, g), rot=(0, math.radians(16), 0), mat=m_trim, bevel=0.004)
    # Side decal plates carrying crisp `DDR5-6400` branding
    add_uv_plate(
        "RAM_LabelFront",
        (0.245, -0.0295, -0.36),
        (0.245, -0.0295, 0.36),
        (0.065, -0.0295, 0.36),
        (0.065, -0.0295, -0.36),
        m_label,
    )
    add_uv_plate(
        "RAM_LabelBack",
        (0.245, 0.0295, 0.36),
        (0.245, 0.0295, -0.36),
        (0.065, 0.0295, -0.36),
        (0.065, 0.0295, 0.36),
        m_label,
    )
    # Subtle frosted translucent top diffuser bar + brushed aluminum claw caps
    add_box("RAM_DiffuserBar", (0.036, 0.042, 0.85), (0.280, 0, 0), mat=m_diff, bevel=0.008, segs=2)
    for cz in (-0.42, -0.22, 0.0, 0.22, 0.42):
        add_box(f"RAM_Claw_{cz}", (0.040, 0.056, 0.024), (0.278, 0, cz), mat=m_trim, bevel=0.005, segs=2)

    export_glb("ram_ddr5.glb")


def make_nvme_ssd():
    """Sleek M.2 2280 NVMe SSD with ribbed graphite heatsink, copper thermal shim,
    crisp nvme_label.png, notched M-key gold contacts, and brass standoff screw."""
    clear_scene()
    m_pcb = make_mat("NVMe_PCB", (0.04, 0.045, 0.06, 1), metallic=0.15, roughness=0.48)
    m_sink = make_mat("NVMe_Sink", (0.14, 0.16, 0.19, 1), metallic=0.88, roughness=0.26)
    m_copper = make_mat("NVMe_Cu", (0.82, 0.48, 0.26, 1), metallic=0.94, roughness=0.22)
    m_gold = make_mat("NVMe_Gold", (0.90, 0.72, 0.22, 1), metallic=0.96, roughness=0.18)
    m_steel = make_mat("NVMe_Screw", (0.80, 0.82, 0.86, 1), metallic=0.95, roughness=0.18)
    m_label = make_tex_mat("NVMe_LabelMat", "nvme_label.png", metallic=0.55, roughness=0.34)

    add_box("NVMe_PCB", (0.024, 0.74, 0.225), (0, 0, 0), mat=m_pcb, bevel=0.003)
    # Notched M-key gold contacts
    add_box("NVMe_PinsA", (0.026, 0.056, 0.152), (0, -0.354, -0.028), mat=m_gold)
    add_box("NVMe_PinsB", (0.026, 0.056, 0.036), (0, -0.354, 0.088), mat=m_gold)
    add_box("NVMe_CuShim", (0.014, 0.58, 0.205), (0.018, 0.02, 0), mat=m_copper)
    add_box("NVMe_Base", (0.046, 0.60, 0.215), (0.038, 0.02, 0), mat=m_sink, bevel=0.009, segs=2)
    # Side cooling ribs framing crisp center label plate
    for z_r in (-0.084, 0.084):
        add_box(f"NVMe_Rib_{z_r}", (0.026, 0.56, 0.028), (0.068, 0.02, z_r), mat=m_sink, bevel=0.006, segs=2)
    add_uv_plate(
        "NVMe_Decal",
        (0.063, -0.26, -0.068),
        (0.063, 0.30, -0.068),
        (0.063, 0.30, 0.068),
        (0.063, -0.26, 0.068),
        m_label,
    )
    add_cyl("NVMe_Standoff", 0.030, 0.016, (0.016, 0.362, 0), rot=(0, math.pi / 2, 0), verts=6, mat=m_gold)
    add_cyl("NVMe_Screw", 0.024, 0.022, (0.030, 0.362, 0), rot=(0, math.pi / 2, 0), verts=16, mat=m_steel, bevel=0.003)

    export_glb("nvme_ssd.glb")


def make_cpu_chip():
    """Authentic AM5 scalloped 8-wing brushed-nickel IHS with beveled slopes,
    laser-etched cpu_ihs.png top, emerald PCB substrate, and SMD capacitor banks."""
    clear_scene()
    m_pcb = make_mat("CPU_PCB", (0.045, 0.22, 0.155, 1), metallic=0.14, roughness=0.40)
    m_ihs = make_mat("CPU_IHS", (0.76, 0.78, 0.82, 1), metallic=0.95, roughness=0.22)
    m_ihs_tex = make_tex_mat("CPU_IHSMat", "cpu_ihs.png", metallic=0.88, roughness=0.24)
    m_gold = make_mat("CPU_Gold", (0.92, 0.74, 0.24, 1), metallic=0.96, roughness=0.18)
    m_smd = make_mat("CPU_SMD", (0.58, 0.40, 0.22, 1), metallic=0.35, roughness=0.40)

    add_box("CPU_Sub", (0.022, 0.36, 0.36), (0.011, 0, 0), mat=m_pcb, bevel=0.006, segs=2)
    # AM5 8-wing scalloped nickel heat spreader with beveled perimeter slopes
    add_box("CPU_IHS_Core", (0.034, 0.245, 0.245), (0.034, 0, 0), mat=m_ihs, bevel=0.016, segs=3)
    for t in (-0.072, 0.072):
        add_box(f"IHS_TabY_{t}", (0.026, 0.32, 0.068), (0.031, 0, t), mat=m_ihs, bevel=0.009, segs=2)
        add_box(f"IHS_TabZ_{t}", (0.026, 0.068, 0.32), (0.031, t, 0), mat=m_ihs, bevel=0.009, segs=2)
    add_box("CPU_IHS_Crown", (0.010, 0.215, 0.215), (0.050, 0, 0), mat=m_ihs, bevel=0.004, segs=2)
    # Exact UV-mapped laser-etched IHS crown
    add_uv_plate(
        "CPU_IHS_Etch",
        (0.0562, -0.104, -0.104),
        (0.0562, 0.104, -0.104),
        (0.0562, 0.104, 0.104),
        (0.0562, -0.104, 0.104),
        m_ihs_tex,
    )
    # Miniature SMD decoupling capacitor arrays tucked into ALL 8 scalloped notches
    for sy in (-0.146, 0.146):
        for sz in (-0.022, 0.0, 0.022, -0.125, 0.125):
            add_box(f"SMD_Y_{sy}_{sz}", (0.010, 0.016, 0.011), (0.025, sy, sz), mat=m_smd)
    for sz in (-0.146, 0.146):
        for sy in (-0.022, 0.0, 0.022):
            add_box(f"SMD_Z_{sy}_{sz}", (0.010, 0.011, 0.016), (0.025, sy, sz), mat=m_smd)
    add_box("CPU_AlignArrow", (0.010, 0.032, 0.032), (0.025, -0.148, -0.148), mat=m_gold, bevel=0.002)

    export_glb("cpu_chip.glb")


def make_case_fan():
    """Precision 120mm chassis fan: beveled square frame, rubber damper corner pads,
    4 curved rear stator struts, brushed aluminum bearing cap, true curved 11-blade airfoil rotor."""
    clear_scene()
    m_frame = make_mat("CFan_Frame", (0.11, 0.12, 0.145, 1), metallic=0.25, roughness=0.44)
    m_pad = make_mat("CFan_Pad", (0.28, 0.29, 0.35, 1), metallic=0.04, roughness=0.82)
    m_blade = make_mat("CFan_Blade", (0.16, 0.175, 0.215, 1), metallic=0.22, roughness=0.38)
    m_hub = make_mat("CFan_Hub", (0.72, 0.74, 0.80, 1), metallic=0.95, roughness=0.16)

    build_axial_fan("CaseFan0", 0.365, 0.105, (0, 0, 0), (0, 0, 0),
                    m_frame, m_blade, m_hub, blades=11, add_square_frame=True, pad_mat=m_pad)

    export_glb("case_fan.glb")


def make_sata_ssd():
    """Chamfered CNC brushed 2.5" SATA SSD with crisp sata_label.png, recessed corner screws,
    and authentic L-shaped gold SATA data + power contact tongues."""
    clear_scene()
    m_body = make_mat("SSD_Body", (0.14, 0.155, 0.19, 1), metallic=0.82, roughness=0.28)
    m_gold = make_mat("SSD_Gold", (0.92, 0.74, 0.22, 1), metallic=0.96, roughness=0.18)
    m_steel = make_mat("SSD_Screw", (0.78, 0.80, 0.84, 1), metallic=0.94, roughness=0.20)
    m_black = make_mat("SSD_Black", (0.04, 0.045, 0.055, 1), metallic=0.10, roughness=0.58)
    m_label = make_tex_mat("SSD_LabelMat", "sata_label.png", metallic=0.60, roughness=0.32)

    add_box("SSD_Shell", (0.062, 0.68, 0.46), (0.031, 0, 0), mat=m_body, bevel=0.015, segs=3)
    # Exact 2:1 aspect ratio decal plate on top face (normal +X -> +Y_case UP after scene3d rotation)
    add_uv_plate(
        "SSD_Decal",
        (0.0635, 0.115, -0.20),
        (0.0635, 0.115, 0.20),
        (0.0635, -0.085, 0.20),
        (0.0635, -0.085, -0.20),
        m_label,
    )
    for sx in (-0.28, 0.28):
        for sz in (-0.175, 0.175):
            add_cyl(f"SSD_Bolt_{sx}_{sz}", 0.016, 0.008, (0.063, sx, sz), rot=(0, math.pi / 2, 0), verts=10, mat=m_steel, bevel=0.002)
    # Recessed black connector shroud + gold L-shaped SATA data & power tongues
    add_box("SSD_ConnBase", (0.030, 0.032, 0.34), (0.018, -0.342, 0.0), mat=m_black)
    add_box("SSD_SATA_Data", (0.014, 0.036, 0.10), (0.022, -0.350, -0.10), mat=m_gold)
    add_box("SSD_SATA_Pwr", (0.014, 0.036, 0.18), (0.022, -0.350, 0.075), mat=m_gold)

    export_glb("sata_ssd.glb")


def make_mb_heatsink():
    """ASUS ProArt / MSI MAG inspired motherboard hardware assembly:
    faceted rear I/O VRM armor, curved copper VRM bridge heatpipe, 12-phase rounded ferrite chokes
    & solid caps w/ polarity bands, multi-piece AM5 steel ILM + curved lever, 4× keyed DDR5 DIMM
    sockets w/ spring latches, steel-armored PCIe x16 w/ release tab, angular chipset block,
    CR2032 CMOS clip, 24-pin/8+8-pin/SATA/F_PANEL headers, realistic stacked rear I/O ports."""
    clear_scene()
    m_alu = make_mat("MB_Alu", (0.14, 0.155, 0.19, 1), metallic=0.86, roughness=0.28)
    m_alu_dark = make_mat("MB_AluDark", (0.08, 0.085, 0.105, 1), metallic=0.80, roughness=0.34)
    m_silver = make_mat("MB_Silver", (0.76, 0.78, 0.83, 1), metallic=0.95, roughness=0.18)
    m_copper = make_mat("MB_Copper", (0.82, 0.47, 0.25, 1), metallic=0.96, roughness=0.20)
    m_slot = make_mat("MB_Slot", (0.06, 0.065, 0.08, 1), metallic=0.18, roughness=0.52)
    m_latch = make_mat("MB_Latch", (0.34, 0.35, 0.40, 1), metallic=0.16, roughness=0.46)
    m_choke = make_mat("MB_Choke", (0.12, 0.13, 0.16, 1), metallic=0.48, roughness=0.46)
    m_cap_band = make_mat("MB_CapBand", (0.09, 0.09, 0.16, 1), metallic=0.35, roughness=0.36)
    m_gold = make_mat("MB_Gold", (0.92, 0.74, 0.22, 1), metallic=0.96, roughness=0.18)
    m_usb_blue = make_mat("MB_USBBlue", (0.12, 0.46, 0.88, 1), metallic=0.18, roughness=0.35)
    m_usb_red = make_mat("MB_USBRed", (0.80, 0.18, 0.22, 1), metallic=0.18, roughness=0.35)
    m_audio_g = make_mat("MB_AudG", (0.20, 0.74, 0.42, 1), metallic=0.18, roughness=0.4)
    m_audio_p = make_mat("MB_AudP", (0.88, 0.34, 0.56, 1), metallic=0.18, roughness=0.4)
    m_black = make_mat("MB_Black", (0.025, 0.028, 0.036, 1), metallic=0.08, roughness=0.6)

    # Tall stepped faceted rear I/O VRM heatsink shroud along +Y (rear edge -> -Z_case)
    add_box("MB_IO_Shroud", (0.22, 0.26, 0.78), (0.11, 0.66, 0.45), mat=m_alu, bevel=0.022, segs=3)
    add_box("MB_IO_Cap", (0.026, 0.23, 0.68), (0.226, 0.66, 0.45), mat=m_alu_dark, bevel=0.008, segs=2)
    add_box("MB_IO_TrimBar", (0.016, 0.022, 0.62), (0.244, 0.59, 0.45), mat=m_silver, bevel=0.004)
    for k in range(5):
        add_box(f"MB_IO_Fin_{k}", (0.16, 0.016, 0.62), (0.105, 0.56 + k * 0.044, 0.45), mat=m_silver, bevel=0.003)

    # Detailed stacked rear I/O port tower facing +Y (rear exhaust wall)
    for zi, (zpos, pmat) in enumerate([(0.72, m_black), (0.58, m_usb_red), (0.44, m_usb_blue), (0.30, m_usb_blue)]):
        add_box(f"IO_PortShell_{zi}", (0.135, 0.062, 0.105), (0.11, 0.805, zpos), mat=m_silver, bevel=0.005, segs=2)
        add_box(f"IO_PortIn_{zi}", (0.102, 0.066, 0.068), (0.11, 0.812, zpos), mat=pmat)
    # RJ45 2.5G LAN stacked cube + USB-C port
    add_box("IO_RJ45_Shell", (0.145, 0.068, 0.12), (0.115, 0.805, 0.12), mat=m_silver, bevel=0.005)
    add_box("IO_RJ45_Hole", (0.095, 0.072, 0.078), (0.115, 0.812, 0.12), mat=m_black)
    add_box("IO_USBC_Shell", (0.09, 0.055, 0.042), (0.10, 0.808, -0.02), mat=m_silver, bevel=0.010, segs=2)
    add_box("IO_USBC_Hole", (0.068, 0.060, 0.022), (0.10, 0.812, -0.02), mat=m_black, bevel=0.005)
    # Gold SMA Wi-Fi antenna jacks + audio 3.5mm color-coded rings
    for gz in (-0.11, -0.18):
        add_cyl(f"IO_SMA_{gz}", 0.018, 0.062, (0.09, 0.815, gz), rot=(math.pi / 2, 0, 0), verts=6, mat=m_gold)
    add_cyl("IO_AudG", 0.021, 0.048, (0.13, 0.815, -0.26), rot=(math.pi / 2, 0, 0), verts=14, mat=m_audio_g)
    add_cyl("IO_AudP", 0.021, 0.048, (0.13, 0.815, -0.32), rot=(math.pi / 2, 0, 0), verts=14, mat=m_audio_p)

    # Top stepped VRM heatsink fin block
    add_box("MB_Top_VRM", (0.175, 0.58, 0.165), (0.088, 0.18, 0.785), mat=m_alu, bevel=0.018, segs=3)
    for k in range(8):
        add_box(f"MB_TVRM_Fin_{k}", (0.195, 0.018, 0.135), (0.098, -0.065 + k * 0.070, 0.785), mat=m_silver, bevel=0.003)

    # Curved copper VRM heatpipe bridging rear I/O shroud and top VRM fin block!
    vrm_pipe_pts = [
        (0.11, 0.02, 0.785),
        (0.13, 0.36, 0.785),
        (0.14, 0.52, 0.755),
        (0.14, 0.59, 0.65),
        (0.12, 0.60, 0.24),
    ]
    add_curve_tube("MB_VRM_Heatpipe", vrm_pipe_pts, radius=0.018, mat=m_copper, res_u=14, bevel_res=5)

    # 12-phase rounded ferrite chokes + cylindrical solid caps w/ dark indigo polarity bands
    for i in range(6):
        vz = 0.24 + i * 0.078
        add_box(f"VRM_Choke_R_{i}", (0.070, 0.056, 0.056), (0.035, 0.44, vz), mat=m_choke, bevel=0.010, segs=2)
        add_box(f"VRM_ChokeRim_R_{i}", (0.006, 0.044, 0.008), (0.071, 0.44, vz), mat=m_silver)
        add_cyl(f"VRM_Cap_R_{i}", 0.021, 0.064, (0.032, 0.365, vz), rot=(0, math.pi / 2, 0), verts=16, mat=m_silver, bevel=0.003)
        add_cyl(f"VRM_CapBand_R_{i}", 0.0215, 0.020, (0.065, 0.365, vz), rot=(0, math.pi / 2, 0), verts=16, mat=m_cap_band)
    for i in range(4):
        vy = 0.04 + i * 0.082
        add_box(f"VRM_Choke_T_{i}", (0.070, 0.056, 0.056), (0.035, vy, 0.65), mat=m_choke, bevel=0.010, segs=2)
        add_cyl(f"VRM_Cap_T_{i}", 0.021, 0.064, (0.032, vy, 0.58), rot=(0, math.pi / 2, 0), verts=16, mat=m_silver, bevel=0.003)
        add_cyl(f"VRM_CapBand_T_{i}", 0.0215, 0.020, (0.065, vy, 0.58), rot=(0, math.pi / 2, 0), verts=16, mat=m_cap_band)

    # Multi-piece steel AM5/LGA CPU socket ILM frame & smooth curved hinged tension lever
    add_box("CPU_SocketBed", (0.024, 0.41, 0.41), (0.012, 0.16, 0.46), mat=m_slot, bevel=0.006, segs=2)
    add_box("CPU_SocketPadField", (0.008, 0.30, 0.30), (0.025, 0.16, 0.46), mat=m_gold)
    add_box("CPU_ILM_Top", (0.034, 0.44, 0.042), (0.018, 0.16, 0.65), mat=m_silver, bevel=0.005, segs=2)
    add_box("CPU_ILM_Bot", (0.034, 0.44, 0.042), (0.018, 0.16, 0.27), mat=m_silver, bevel=0.005, segs=2)
    add_box("CPU_ILM_SideL", (0.032, 0.034, 0.34), (0.017, 0.365, 0.46), mat=m_silver, bevel=0.004)
    add_box("CPU_ILM_SideR", (0.032, 0.034, 0.34), (0.017, -0.045, 0.46), mat=m_silver, bevel=0.004)
    lever_pts = [
        (0.024, -0.035, 0.65),
        (0.038, -0.072, 0.62),
        (0.036, -0.076, 0.30),
        (0.026, -0.068, 0.24),
        (0.046, -0.095, 0.24),
    ]
    add_curve_tube("CPU_ILM_Lever", lever_pts, radius=0.0085, mat=m_silver, res_u=10, bevel_res=4)

    # 4× keyed dual-channel DDR5 DIMM sockets w/ central notch & sculpted spring latches
    for i in range(4):
        dy = -0.22 - i * 0.072
        add_box(f"DIMM_SlotT_{i}", (0.046, 0.036, 0.425), (0.023, dy, 0.675), mat=m_slot, bevel=0.005)
        add_box(f"DIMM_SlotB_{i}", (0.046, 0.036, 0.425), (0.023, dy, 0.235), mat=m_slot, bevel=0.005)
        add_box(f"DIMM_Key_{i}", (0.048, 0.030, 0.022), (0.024, dy, 0.455), mat=m_latch)
        add_box(f"DIMM_LatchT_{i}", (0.062, 0.040, 0.046), (0.032, dy, 0.915), mat=m_latch, bevel=0.006, segs=2)
        add_box(f"DIMM_LatchB_{i}", (0.062, 0.040, 0.046), (0.032, dy, 0.002), mat=m_latch, bevel=0.006, segs=2)

    # Stainless-steel-armored primary PCIe 5.0 x16 slot w/ release paddle + secondary x16 & x1
    add_box("MB_PCIe_Armor", (0.074, 0.88, 0.076), (0.037, 0.22, -0.34), mat=m_silver, bevel=0.008, segs=2)
    add_box("MB_PCIe_Inner", (0.078, 0.82, 0.034), (0.039, 0.22, -0.34), mat=m_slot)
    add_box("MB_PCIe_Tab", (0.074, 0.065, 0.095), (0.037, -0.24, -0.34), mat=m_latch, bevel=0.008)
    add_box("MB_PCIe_2", (0.056, 0.84, 0.054), (0.028, 0.22, -0.62), mat=m_slot, bevel=0.005)
    add_box("MB_PCIe_x1", (0.052, 0.24, 0.046), (0.026, 0.46, -0.18), mat=m_slot, bevel=0.005)

    # Angular faceted chipset heatsink block w/ chamfered channels & silver trim strip
    add_box("MB_Chipset", (0.088, 0.49, 0.43), (0.044, -0.46, -0.56), mat=m_alu, bevel=0.018, segs=3)
    add_box("MB_Chipset_Inset", (0.016, 0.40, 0.14), (0.088, -0.46, -0.45), mat=m_alu_dark, bevel=0.005)
    add_box("MB_Chipset_Cap", (0.018, 0.36, 0.022), (0.094, -0.46, -0.42), mat=m_silver, bevel=0.004)
    for k in range(3):
        add_box(f"MB_CS_Rib_{k}", (0.018, 0.42, 0.018), (0.090, -0.46, -0.57 - k * 0.062), mat=m_silver, bevel=0.003)

    # CR2032 CMOS coin battery in stainless clip
    add_cyl("MB_CMOS_Holder", 0.092, 0.022, (0.011, -0.14, -0.66), rot=(0, math.pi / 2, 0), verts=26, mat=m_slot, bevel=0.004)
    add_cyl("MB_CMOS", 0.077, 0.028, (0.021, -0.14, -0.66), rot=(0, math.pi / 2, 0), verts=26, mat=m_silver, bevel=0.004)
    add_box("MB_CMOS_Clip", (0.012, 0.040, 0.105), (0.036, -0.185, -0.66), mat=m_silver, bevel=0.002)

    # 24-pin ATX header (front edge -Y), 8+8-pin EPS CPU header (top-rear), 4× right-angle SATA ports
    add_box("HDR_24Pin", (0.068, 0.084, 0.48), (0.034, -0.76, 0.22), mat=m_slot, bevel=0.005)
    add_box("HDR_8Pin", (0.064, 0.225, 0.074), (0.032, 0.42, 0.88), mat=m_slot, bevel=0.005)
    for s in range(4):
        add_box(f"HDR_SATA_{s}", (0.058, 0.074, 0.062), (0.029, -0.76, -0.42 - s * 0.085), mat=m_slot, bevel=0.004)
    # Front-panel gold pin header array
    for px in range(5):
        for pz in (-0.87, -0.895):
            add_cyl(f"FPanel_{px}_{pz}", 0.007, 0.042, (0.021, -0.66 + px * 0.028, pz), rot=(0, math.pi / 2, 0), verts=8, mat=m_gold)

    export_glb("mb_heatsink.glb")


def make_psu():
    """Modular ATX 3.0 850W PSU: matte textured steel shell, recessed concentric fan grille,
    crisp psu_label.png side rating sticker, 8-socket modular bank, IEC C14 + red rocker switch."""
    clear_scene()
    m_body = make_mat("PSU_Body", (0.10, 0.105, 0.125, 1), metallic=0.62, roughness=0.40)
    m_trim = make_mat("PSU_Trim", (0.30, 0.32, 0.38, 1), metallic=0.84, roughness=0.26)
    m_sock = make_mat("PSU_Sock", (0.025, 0.028, 0.036, 1), metallic=0.10, roughness=0.58)
    m_gold = make_mat("PSU_Gold", (0.90, 0.72, 0.24, 1), metallic=0.95, roughness=0.20)
    m_red = make_mat("PSU_Red", (0.80, 0.18, 0.22, 1), metallic=0.12, roughness=0.42)
    m_label = make_tex_mat("PSU_LabelMat", "psu_label.png", metallic=0.28, roughness=0.42)

    add_box("PSU_Shell", (0.94, 1.08, 0.62), (0, 0, 0), mat=m_body, bevel=0.028, segs=3)
    # Exact 4:1 PSU specification decal plate on visible glass-facing (+X) side
    add_uv_plate(
        "PSU_LabelPlate",
        (0.472, -0.44, -0.11),
        (0.472, 0.44, -0.11),
        (0.472, 0.44, 0.11),
        (0.472, -0.44, 0.11),
        m_label,
    )
    # Recessed circular concentric fan grille on top (+Z)
    add_cyl("PSU_FanWell", 0.36, 0.016, (0, 0, 0.306), verts=36, mat=m_sock)
    for r_ring in (0.12, 0.21, 0.30, 0.38):
        add_cyl(f"PSU_GrilleRing_{r_ring}", r_ring, 0.018, (0, 0, 0.312), verts=32, mat=m_trim)
        add_cyl(f"PSU_GrilleHole_{r_ring}", r_ring - 0.018, 0.020, (0, 0, 0.3125), verts=32, mat=m_sock)
    add_cyl("PSU_FanHub", 0.09, 0.024, (0, 0, 0.315), verts=20, mat=m_trim, bevel=0.004)
    # Modular socket bank on front (-Y -> +Z_case into shroud)
    for r in (-0.14, 0.14):
        for c in (-0.28, -0.08, 0.12, 0.30):
            add_box(f"Mod_{r}_{c}", (0.135, 0.040, 0.115), (c, -0.545, r), mat=m_sock, bevel=0.005)
    # Rear IEC C14 AC inlet w/ 3 brass prongs + sculpted red rocker switch + rear exhaust vents (+Y -> -Z_case out rear!)
    add_box("PSU_IEC", (0.20, 0.036, 0.13), (-0.20, 0.544, 0.04), mat=m_sock, bevel=0.006)
    for px, pz in [(-0.245, 0.02), (-0.155, 0.02), (-0.20, 0.07)]:
        add_box(f"IEC_Pin_{px}_{pz}", (0.014, 0.024, 0.030), (px, 0.548, pz), mat=m_gold)
    add_box("PSU_SwitchFrame", (0.125, 0.032, 0.095), (0.10, 0.543, 0.04), mat=m_sock, bevel=0.004)
    add_box("PSU_Switch", (0.088, 0.040, 0.068), (0.10, 0.550, 0.04), rot=(math.radians(-10), 0, 0), mat=m_red, bevel=0.006)
    for row in range(3):
        for col in range(4):
            add_box(f"PSU_Vent_{row}_{col}", (0.13, 0.022, 0.032), (-0.26 + col * 0.17, 0.542, -0.14 - row * 0.055), mat=m_sock)

    export_glb("psu.glb")


def make_monitor_shell():
    """Apple Studio Display / Dell UltraSharp inspired ultra-slim CNC brushed aluminum monitor:
    gently tapered rear backshell, machined rounded L-stand neck w/ oval cable pass-through hole,
    slim chamfered baseplate, tight crisp inner bezel clearing z=0.049 (screen sits at z=0.058)."""
    clear_scene()
    m_bezel = make_mat("Mon_Bezel", (0.04, 0.042, 0.050, 1), metallic=0.20, roughness=0.40)
    m_alum = make_mat("Mon_Alum", (0.72, 0.74, 0.78, 1), metallic=0.92, roughness=0.20)
    m_dark_alum = make_mat("Mon_DarkAlum", (0.28, 0.30, 0.35, 1), metallic=0.88, roughness=0.28)

    # Gently tapered curved CNC aluminum rear enclosure
    bm = bmesh.new()
    # Front plate (-Y) -> rear stepped tapered edge (+Y)
    w, h = 3.44, 2.06
    v0 = bm.verts.new((-w / 2, -0.022, 1.78 - h / 2))
    v1 = bm.verts.new((w / 2, -0.022, 1.78 - h / 2))
    v2 = bm.verts.new((w / 2, -0.022, 1.78 + h / 2))
    v3 = bm.verts.new((-w / 2, -0.022, 1.78 + h / 2))
    tw, th = 3.24, 1.88
    v4 = bm.verts.new((-tw / 2, 0.078, 1.78 - th / 2))
    v5 = bm.verts.new((tw / 2, 0.078, 1.78 - th / 2))
    v6 = bm.verts.new((tw / 2, 0.078, 1.78 + th / 2))
    v7 = bm.verts.new((-tw / 2, 0.078, 1.78 + th / 2))
    bm.faces.new((v0, v3, v2, v1))
    bm.faces.new((v4, v5, v6, v7))
    bm.faces.new((v0, v1, v5, v4))
    bm.faces.new((v1, v2, v6, v5))
    bm.faces.new((v2, v3, v7, v6))
    bm.faces.new((v3, v0, v4, v7))
    mesh = bpy.data.meshes.new("Mon_AlumBackMesh")
    bm.to_mesh(mesh)
    bm.free()
    back = bpy.data.objects.new("Mon_AlumBack", mesh)
    bpy.context.collection.objects.link(back)
    back.data.materials.append(m_alum)
    add_bevel(back, 0.026, 3, 24)

    # Tight front anodized inner bezel (max Blender -Y = -0.048 -> glTF +Z = 0.048 < screen z=0.058!)
    add_box("Mon_FrontBezel", (3.38, 0.024, 2.00), (0, -0.036, 1.78), mat=m_bezel, bevel=0.010, segs=2)

    # Machined L-stand neck with clean Boolean oval cable pass-through hole!
    arm = add_box("Mon_Arm", (0.29, 0.058, 1.48), (0, 0.25, 0.78), rot=(math.radians(-6), 0, 0), mat=m_alum, bevel=0.020, segs=3)
    cutter = add_cyl("Mon_HoleCutter", 0.072, 0.30, (0, 0.27, 0.48), rot=(math.pi / 2, 0, 0), verts=24)
    cutter.scale = (1.0, 1.55, 1.0)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    mod_b = arm.modifiers.new(name="CableHole", type="BOOLEAN")
    mod_b.operation = "DIFFERENCE"
    mod_b.object = cutter
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.modifier_apply(modifier=mod_b.name)
    bpy.data.objects.remove(cutter, do_unlink=True)
    set_smooth(arm)

    # Dark anodized pass-through liner ring hint + sculpted hinge yoke + slim chamfered baseplate
    add_box("Mon_Hinge", (0.34, 0.115, 0.22), (0, 0.11, 1.56), mat=m_alum, bevel=0.024, segs=3)
    add_box("Mon_RearHub", (0.58, 0.042, 0.38), (0, 0.078, 1.56), mat=m_dark_alum, bevel=0.014, segs=2)
    add_box("Mon_Base", (1.26, 0.78, 0.032), (0, 0.14, 0.016), mat=m_alum, bevel=0.014, segs=3)
    # Recessed rubber pad foot rim underside
    add_box("Mon_BaseFoot", (1.16, 0.68, 0.008), (0, 0.14, 0.004), mat=m_bezel, bevel=0.003)

    export_glb("monitor_shell.glb")


# Exact 65% key layout synchronized with generate_textures.py KEY_ROWS!
KEY_ROWS = [
    (0.28, [
        (1.0, "accent"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"),
        (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"),
        (1.0, "alpha"), (1.8, "mod"),
    ]),
    (0.14, [
        (1.4, "mod"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"),
        (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"),
        (1.0, "alpha"), (1.4, "mod"),
    ]),
    (0.00, [
        (1.7, "mod"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"),
        (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"),
        (2.1, "accent"), (1.0, "mod"),
    ]),
    (-0.14, [
        (2.1, "mod"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"),
        (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.0, "alpha"), (1.7, "mod"),
        (1.0, "mod"), (1.0, "mod"),
    ]),
    (-0.28, [
        (1.25, "mod"), (1.25, "mod"), (1.25, "mod"), (6.05, "space"), (1.0, "mod"), (1.0, "mod"),
        (1.0, "mod"), (1.0, "mod"), (1.0, "mod"), (1.0, "mod"),
    ]),
]


def add_sculpted_keycap(name, w, d, h, loc, tilt_rad, mat_skirt, mat_atlas, u0, v0, u1, v1):
    """Builds an OEM/Cherry-style tapered keycap with a sculpted concave dished top mapped to keycap_atlas.png."""
    bm = bmesh.new()
    bw, bd = w * 0.5, d * 0.5
    tw, td = (w - 0.024) * 0.5, (d - 0.028) * 0.5
    tw = max(0.015, tw)
    td = max(0.015, td)

    b0 = bm.verts.new((-bw, -bd, 0.0))
    b1 = bm.verts.new((bw, -bd, 0.0))
    b2 = bm.verts.new((bw, bd, 0.0))
    b3 = bm.verts.new((-bw, bd, 0.0))
    t0 = bm.verts.new((-tw, -td, h))
    t1 = bm.verts.new((tw, -td, h))
    t2 = bm.verts.new((tw, td, h))
    t3 = bm.verts.new((-tw, td, h))
    tc = bm.verts.new((0.0, 0.0, h - 0.006))

    uv_layer = bm.loops.layers.uv.new("UVMap")

    for fv in [(b0, b1, t1, t0), (b1, b2, t2, t1), (b2, b3, t3, t2), (b3, b0, t0, t3)]:
        f = bm.faces.new(fv)
        f.material_index = 0
        f.smooth = True

    pad_u = (u1 - u0) * 0.04
    pad_v = (v1 - v0) * 0.04
    iu0, iu1 = u0 + pad_u, u1 - pad_u
    iv0, iv1 = v0 + pad_v, v1 - pad_v
    iuc, ivc = (iu0 + iu1) * 0.5, (iv0 + iv1) * 0.5

    top_tris = [
        ((t0, t1, tc), [(iu0, iv0), (iu1, iv0), (iuc, ivc)]),
        ((t1, t2, tc), [(iu1, iv0), (iu1, iv1), (iuc, ivc)]),
        ((t2, t3, tc), [(iu1, iv1), (iu0, iv1), (iuc, ivc)]),
        ((t3, t0, tc), [(iu0, iv1), (iu0, iv0), (iuc, ivc)]),
    ]
    for verts, uvs in top_tris:
        f = bm.faces.new(verts)
        f.material_index = 1
        f.smooth = False
        for loop, uv in zip(f.loops, uvs):
            loop[uv_layer].uv = uv

    mesh = bpy.data.meshes.new(f"{name}_Mesh")
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(mat_skirt)
    obj.data.materials.append(mat_atlas)
    obj.location = loc
    obj.rotation_euler = (tilt_rad, 0, 0)
    return obj


def make_keyboard():
    """Sculpted 6° wedge CNC anodized aluminum 65% mechanical keyboard:
    rounded chamfers, rear brass weight strip, recessed matte switch plate,
    66 sculpted dished PBT keycaps w/ undistorted legends, PgUp/PgDn/Del nav column,
    and knurled machined aluminum rotary volume knob cleanly nested at top-right."""
    clear_scene()
    m_case = make_mat("KB_Alum", (0.12, 0.13, 0.16, 1), metallic=0.86, roughness=0.25)
    m_brass = make_mat("KB_Brass", (0.76, 0.58, 0.28, 1), metallic=0.94, roughness=0.20)
    m_plate = make_mat("KB_Plate", (0.045, 0.048, 0.06, 1), metallic=0.45, roughness=0.42)
    m_alpha = make_mat("KB_Alpha", (0.085, 0.09, 0.118, 1), metallic=0.02, roughness=0.72)
    m_mod = make_mat("KB_Mod", (0.052, 0.056, 0.076, 1), metallic=0.02, roughness=0.74)
    m_accent = make_mat("KB_Esc", (0.50, 0.15, 0.085, 1), metallic=0.02, roughness=0.66)
    m_knob = make_mat("KB_Knob", (0.72, 0.74, 0.78, 1), metallic=0.95, roughness=0.18)
    m_atlas = make_tex_mat("KB_AtlasMat", "keycap_atlas.png", metallic=0.02, roughness=0.70)

    tilt = math.radians(6.0)
    add_box("KB_Base", (2.58, 0.90, 0.105), (0, 0, 0.060), rot=(tilt, 0, 0), mat=m_case, bevel=0.026, segs=3)
    add_box("KB_RearAccent", (2.46, 0.042, 0.074), (0, 0.438, 0.102), rot=(tilt, 0, 0), mat=m_brass, bevel=0.008, segs=2)
    add_box("KB_Plate", (2.44, 0.76, 0.024), (0, 0, 0.104), rot=(tilt, 0, 0), mat=m_plate)

    # Full 15.8-unit width centered inside 2.58 chassis!
    unit = 0.150
    left_edge = -(15.8 * unit) * 0.5  # -1.185

    # Knurled machined aluminum rotary volume knob cleanly seated in the top-right 1u × 2-row corner bay!
    knob_x = left_edge + 15.3 * unit  # +1.110
    knob_y = 0.210
    knob_z = 0.125 + knob_y * math.tan(tilt)
    add_cyl("KB_KnobBase", 0.062, 0.022, (knob_x, knob_y, knob_z), rot=(tilt, 0, 0), verts=28, mat=m_plate)
    add_cyl("KB_Knob", 0.052, 0.078, (knob_x, knob_y, knob_z + 0.036), rot=(tilt, 0, 0), verts=28, mat=m_knob, bevel=0.007)
    add_cyl("KB_KnobRing", 0.054, 0.012, (knob_x, knob_y, knob_z + 0.022), rot=(tilt, 0, 0), verts=28, mat=m_brass)
    add_cyl("KB_KnobIndicator", 0.009, 0.010, (knob_x, knob_y + 0.028, knob_z + 0.076), rot=(tilt, 0, 0), verts=10, mat=m_accent)

    mat_map = {"alpha": m_alpha, "mod": m_mod, "accent": m_accent, "space": m_alpha}
    COLS, ROWS = 14, 5
    for r_idx, (y_loc, keys) in enumerate(KEY_ROWS):
        cx = left_edge
        z_row = 0.114 + y_loc * math.tan(tilt)
        v0 = 1.0 - (r_idx + 1) / ROWS
        v1 = 1.0 - r_idx / ROWS
        for c_idx, (wu, style) in enumerate(keys):
            kw = wu * unit
            u0 = c_idx / COLS
            u1 = (c_idx + 1) / COLS
            add_sculpted_keycap(
                f"Key_{r_idx}_{c_idx}",
                kw - 0.014,
                0.124,
                0.058,
                (cx + kw / 2, y_loc, z_row),
                tilt,
                mat_map[style],
                m_atlas,
                u0, v0, u1, v1,
            )
            cx += kw

    export_glb("keyboard.glb")


def make_mouse():
    """Subsurf-sculpted organic ergonomic wireless mouse (MX Master / Superlight silhouette):
    arched palm hump, gentle waist taper, clean recessed L/R split seam (NO poking wings!),
    proud knurled metallic scroll wheel + tire, DPI pill, 2 side thumb buttons."""
    clear_scene()
    m_shell = make_mat("Mouse_Shell", (0.075, 0.080, 0.100, 1), metallic=0.05, roughness=0.46)
    m_paddle = make_mat("Mouse_Paddle", (0.095, 0.102, 0.126, 1), metallic=0.05, roughness=0.42)
    m_wheel = make_mat("Mouse_Wheel", (0.76, 0.78, 0.84, 1), metallic=0.96, roughness=0.16)
    m_rubber = make_mat("Mouse_Rubber", (0.032, 0.034, 0.042, 1), metallic=0.04, roughness=0.80)
    m_seam = make_mat("Mouse_Seam", (0.020, 0.022, 0.028, 1), metallic=0.10, roughness=0.65)

    def mouse_surface_z(xn, yn):
        z = math.sqrt(max(0.0, 1.0 - xn * xn - yn * yn))
        if yn < 0:
            z *= max(0.32, 1.0 - 0.34 * ((-yn) ** 1.35))
        else:
            z *= 1.0 + 0.14 * math.sin(min(1.0, yn) * math.pi * 0.85)
        return z * 0.315

    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=26, v_segments=16, radius=1.0)
    for v in bm.verts:
        x, y, z = v.co.x, v.co.y, v.co.z
        if z < 0.0:
            z *= 0.05
        else:
            if y < 0:
                nose_drop = 1.0 - 0.34 * ((-y) ** 1.35)
                z *= max(0.32, nose_drop)
            else:
                palm_swell = 1.0 + 0.14 * math.sin(min(1.0, y) * math.pi * 0.85)
                z *= palm_swell
            if y < -0.10 and z > 0.35:
                for fx in (-0.36, 0.36):
                    d_f = abs(x - fx)
                    if d_f < 0.24:
                        z -= 0.055 * (1.0 - d_f / 0.24) * min(1.0, (-y - 0.10) * 1.4)

        waist = 1.0 - 0.16 * math.exp(-((y - 0.02) / 0.34) ** 2)
        if y < -0.25:
            waist *= 0.96
        x *= 0.295 * waist
        y *= 0.515
        z *= 0.315
        if x < 0 and y > -0.25 and z > 0.02:
            x *= 1.06
            z *= 1.04
        v.co = Vector((x, y, max(0.0, z)))

    mesh = bpy.data.meshes.new("Mouse_BodyMesh")
    bm.to_mesh(mesh)
    bm.free()
    body = bpy.data.objects.new("Mouse_Body", mesh)
    bpy.context.collection.objects.link(body)
    body.data.materials.append(m_shell)
    sub = body.modifiers.new(name="Subsurf", type="SUBSURF")
    sub.levels = 1
    sub.render_levels = 1
    bpy.context.view_layer.objects.active = body
    bpy.ops.object.modifier_apply(modifier=sub.name)
    set_smooth(body)

    # Flush curved L/R center split seam strictly hugging the nose dome (NO protruding wings!)
    seam_pts = []
    for k in range(7):
        yn = -0.92 + k * (0.76 / 6.0)
        seam_pts.append((0.0, yn * 0.515, mouse_surface_z(0.0, yn) - 0.002))
    add_curve_tube("Mouse_CenterSeam", seam_pts, radius=0.006, mat=m_seam, res_u=8, bevel_res=2)

    # Proud grooved aluminum scroll wheel + rubber grip tire nestled cleanly in front channel
    wheel_y = -0.275
    wheel_z = mouse_surface_z(0.0, wheel_y / 0.515) - 0.010
    add_box("Mouse_WheelWell", (0.068, 0.145, 0.036), (0, wheel_y, wheel_z - 0.012), rot=(math.radians(-16), 0, 0), mat=m_seam, bevel=0.006)
    add_cyl("Mouse_Wheel", 0.052, 0.044, (0, wheel_y, wheel_z + 0.002), rot=(0, math.pi / 2, 0), verts=26, mat=m_wheel, bevel=0.006)
    add_cyl("Mouse_WheelTire", 0.0545, 0.018, (0, wheel_y, wheel_z + 0.002), rot=(0, math.pi / 2, 0), verts=26, mat=m_rubber, bevel=0.004)

    # Subtle DPI button pill behind scroll wheel (flush with dome)
    dpi_y = -0.145
    dpi_z = mouse_surface_z(0.0, dpi_y / 0.515) - 0.002
    add_box("Mouse_DPI", (0.032, 0.058, 0.018), (0, dpi_y, dpi_z), rot=(math.radians(-8), 0, 0), mat=m_paddle, bevel=0.006, segs=2)

    # 2 sculpted brushed side thumb buttons tucked cleanly against left flank (-X)
    add_box("Mouse_ThumbF", (0.028, 0.112, 0.038), (-0.256, -0.10, 0.115), rot=(0, math.radians(-12), math.radians(-6)), mat=m_wheel, bevel=0.009, segs=2)
    add_box("Mouse_ThumbB", (0.028, 0.112, 0.038), (-0.254, 0.04, 0.120), rot=(0, math.radians(-12), math.radians(4)), mat=m_wheel, bevel=0.009, segs=2)

    export_glb("mouse.glb")


def make_router_wifi6e():
    """Minimalist UniFi / Studio inspired wireless gateway:
    sculpted tapered rounded ceramic-white pill-tower, brushed aluminum base plinth,
    top ventilation ring, recessed emerald/soft status LED strip, & recessed rear RJ45 ports."""
    clear_scene()
    m_body = make_mat("GW_Body", (0.90, 0.89, 0.92, 1), metallic=0.05, roughness=0.38)
    m_alum = make_mat("GW_Alum", (0.72, 0.74, 0.78, 1), metallic=0.92, roughness=0.22)
    m_top = make_mat("GW_Top", (0.16, 0.17, 0.20, 1), metallic=0.45, roughness=0.45)
    m_port = make_mat("GW_Port", (0.08, 0.09, 0.11, 1), metallic=0.25, roughness=0.55)
    m_led = make_mat("GW_LED", (0.28, 0.80, 0.56, 1), metallic=0.05, roughness=0.2,
                     emission=(0.28, 0.80, 0.56, 1), emission_strength=1.5)

    # Machined aluminum base plinth
    add_box("GW_Base", (0.76, 0.50, 0.044), (0, 0, 0.022), mat=m_alum, bevel=0.018, segs=3)
    # Sculpted rounded matte-ceramic body
    add_box("GW_Shell", (0.82, 0.54, 0.36), (0, 0, 0.215), mat=m_body, bevel=0.095, segs=4)
    # Brushed top trim ring + recessed dark ventilation louver well
    add_box("GW_TopTrim", (0.68, 0.40, 0.024), (0, 0, 0.392), mat=m_alum, bevel=0.012, segs=3)
    add_box("GW_TopVent", (0.60, 0.32, 0.018), (0, 0, 0.400), mat=m_top, bevel=0.008, segs=2)
    for k in range(5):
        add_box(f"GW_Louver_{k}", (0.52, 0.016, 0.014), (0, -0.10 + k * 0.05, 0.408), mat=m_alum, bevel=0.003)
    # Sleek thin recessed status LED strip along front face (-Y -> +Z_case)
    add_box("GW_LEDStrip", (0.24, 0.018, 0.014), (0, -0.268, 0.145), mat=m_led, bevel=0.004)
    # Rear recessed port bay (+Y -> -Z_case) with 4× RJ45 + USB-C power port
    add_box("GW_RearBay", (0.56, 0.026, 0.10), (0, 0.265, 0.105), mat=m_top, bevel=0.008)
    for i, px in enumerate([-0.18, -0.06, 0.06, 0.18]):
        add_box(f"GW_RJ45_{i}", (0.068, 0.028, 0.052), (px, 0.272, 0.105), mat=m_port)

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
    print("[Blender] All 13 showcase industrial Blender 4.0 GLB models exported!")
