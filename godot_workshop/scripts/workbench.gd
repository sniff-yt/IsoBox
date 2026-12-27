extends Node3D

## IsoBox 3D PC Building & Repair Simulator — Godot 4.8 Runtime
## Features verified MIT-licensed real-world PC component GLBs (Wissemm697/pc-builder),
## Poly Haven CC0 studio HDRI, ambientCG CC0 NormalGL/Roughness PBR maps, and
## Fractal North-inspired walnut slats & brass hardware.

const CASE_SCALE := 7.45

const PRESETS := {
	"desk": {"pos": Vector3(-0.35, 2.75, 7.65), "target": Vector3(0.05, 1.50, -0.35), "fov": 40.0},
	"case": {"pos": Vector3(-1.05, 2.20, 1.85), "target": Vector3(2.20, 1.82, -0.35), "fov": 38.0},
	"socket": {"pos": Vector3(-0.10, 2.65, 0.35), "target": Vector3(2.45, 2.38, -0.35), "fov": 32.0},
	"monitor": {"pos": Vector3(-1.35, 1.82, 2.25), "target": Vector3(-1.35, 1.80, -1.10), "fov": 38.0},
	"rear": {"pos": Vector3(1.55, 2.25, -6.15), "target": Vector3(0.95, 1.65, -0.80), "fov": 42.0},
	"periph": {"pos": Vector3(-1.05, 1.95, 2.95), "target": Vector3(-0.85, 0.14, 1.05), "fov": 34.0},
}

var _camera: Camera3D
var _orbit_yaw := -0.05
var _orbit_pitch := 0.16
var _orbit_dist := 7.6
var _target := Vector3(0.05, 1.50, -0.35)
var _goal_yaw := -0.05
var _goal_pitch := 0.16
var _goal_dist := 7.6
var _goal_target := Vector3(0.05, 1.50, -0.35)
var _goal_fov := 40.0
var _dragging := false
var _last_mouse := Vector2.ZERO
var _mouse_mode := false

var _powered_on := true
var _panel_open := false
var _post_error := ""
var _parts := {
	"cpu": true, "cooler": true, "ram": true, "nvme": true,
	"sata": true, "gpu": true, "fans": true, "psu": true, "cables": true,
}

var _pc_group: Node3D
var _case_root: Node3D
var _mb_root: Node3D
var _glass_nodes: Array[Node3D] = []
var _glass_base_z := 0.1141
var _mon_group: Node3D
var _mon_screen: MeshInstance3D
var _mon_mat: StandardMaterial3D
var _mon_led_mat: StandardMaterial3D
var _pwr_led_mat: StandardMaterial3D
var _case_light: OmniLight3D
var _screen_light: OmniLight3D
var _spin_rotors: Array[Dictionary] = []
var _part_groups: Dictionary = {}
var _fan_speed := 0.0
var _js_callbacks: Array = []
var _screen_tex: ImageTexture


func _ready() -> void:
	_setup_environment()
	_setup_lights()
	_setup_camera()
	_build_studio()
	_build_pc()
	_build_peripherals()
	_apply_preset("desk", true)
	_sync_state()
	_setup_js_bridge()
	_notify_host_stage("firstFrame")


func _load_tex(path: String) -> Texture2D:
	if ResourceLoader.exists(path):
		return load(path)
	return null


func _make_pbr_set(dir: String, prefix: String, tint: Color, metallic: float, rough_mult: float, uv_scale: Vector3, normal_scale: float = 0.50, clearcoat: float = 0.0) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = tint
	m.metallic = metallic
	m.roughness = rough_mult
	var col := _load_tex(dir + "/" + prefix + "_Color.jpg")
	if col:
		m.albedo_texture = col
	var rgh := _load_tex(dir + "/" + prefix + "_Roughness.jpg")
	if rgh:
		m.roughness_texture = rgh
		m.roughness = rough_mult
	var nrm := _load_tex(dir + "/" + prefix + "_NormalGL.jpg")
	if nrm:
		m.normal_enabled = true
		m.normal_texture = nrm
		m.normal_scale = normal_scale
	m.uv1_scale = uv_scale
	if clearcoat > 0.0:
		m.clearcoat_enabled = true
		m.clearcoat = clearcoat
		m.clearcoat_roughness = 0.25
	return m


func _make_simple_pbr(albedo: Color, metallic: float, roughness: float, tex_path: String = "", uv_scale: Vector3 = Vector3.ONE) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = albedo
	m.metallic = metallic
	m.roughness = roughness
	if tex_path != "":
		var t := _load_tex(tex_path)
		if t:
			m.albedo_texture = t
			m.uv1_scale = uv_scale
	return m


func _setup_environment() -> void:
	var we := WorldEnvironment.new()
	var env := Environment.new()
	env.tonemap_mode = Environment.TONE_MAPPER_ACES
	env.tonemap_exposure = 0.85
	env.glow_enabled = true
	env.glow_intensity = 0.16
	env.glow_strength = 0.50
	env.glow_bloom = 0.04
	env.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
	env.ambient_light_energy = 0.48
	env.reflected_light_source = Environment.REFLECTION_SOURCE_SKY
	env.background_mode = Environment.BG_COLOR
	env.background_color = Color(0.890, 0.865, 0.942, 1.0)

	var sky := Sky.new()
	var hdr := _load_tex("res://assets/studio.hdr")
	if hdr:
		var psm := PanoramaSkyMaterial.new()
		psm.panorama = hdr
		psm.energy_multiplier = 0.92
		sky.sky_material = psm
	else:
		var psm := ProceduralSkyMaterial.new()
		psm.sky_top_color = Color(0.90, 0.88, 0.96)
		psm.sky_horizon_color = Color(0.96, 0.94, 0.98)
		sky.sky_material = psm
	env.sky = sky
	we.environment = env
	add_child(we)


func _setup_lights() -> void:
	var key := DirectionalLight3D.new()
	key.light_color = Color(1.0, 0.968, 0.935)
	key.light_energy = 1.38
	key.shadow_enabled = true
	key.shadow_bias = 0.025
	key.shadow_normal_bias = 1.1
	key.directional_shadow_mode = DirectionalLight3D.SHADOW_ORTHOGONAL
	key.directional_shadow_max_distance = 16.0
	key.rotation_degrees = Vector3(-42.0, -32.0, 0.0)
	add_child(key)

	var rim := DirectionalLight3D.new()
	rim.light_color = Color(0.84, 0.86, 1.0)
	rim.light_energy = 0.46
	rim.rotation_degrees = Vector3(-26.0, 148.0, 0.0)
	add_child(rim)

	_case_light = OmniLight3D.new()
	_case_light.light_color = Color(0.95, 0.92, 1.0)
	_case_light.light_energy = 1.95
	_case_light.omni_range = 4.6
	_case_light.position = Vector3(1.50, 2.35, 0.15)
	add_child(_case_light)

	_screen_light = OmniLight3D.new()
	_screen_light.light_color = Color(0.76, 0.72, 1.0)
	_screen_light.light_energy = 0.0
	_screen_light.omni_range = 3.6
	_screen_light.position = Vector3(-1.35, 0.95, 0.45)
	add_child(_screen_light)


func _setup_camera() -> void:
	_camera = Camera3D.new()
	_camera.near = 0.05
	_camera.far = 80.0
	_camera.fov = 42.0
	add_child(_camera)


func _add_box(parent: Node3D, size: Vector3, pos: Vector3, mat: Material) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	var bm := BoxMesh.new()
	bm.size = size
	mi.mesh = bm
	mi.position = pos
	mi.material_override = mat
	parent.add_child(mi)
	return mi


func _build_studio() -> void:
	# Rich dark American walnut desk using real ambientCG Wood067 PBR set
	var desk_mat := _make_pbr_set(
		"res://textures/pbr/walnut_wood067", "Wood067_1K-JPG",
		Color(0.92, 0.86, 0.80), 0.02, 0.88, Vector3(3.6, 2.2, 1.0), 0.32, 0.10
	)
	_add_box(self, Vector3(16.0, 0.24, 6.8), Vector3(0.45, -0.12, -0.15), desk_mat)

	# Dark slate-lavender wool felt desk pad
	var felt_mat := _make_simple_pbr(Color(0.30, 0.28, 0.36), 0.0, 0.96, "res://textures/wool_felt.jpg", Vector3(4.5, 2.5, 1.0))
	_add_box(self, Vector3(8.5, 0.030, 4.05), Vector3(-0.35, 0.015, 0.08), felt_mat)

	# M3 Expressive pastel architectural studio cyclorama backdrop shapes
	var lav_a := _make_simple_pbr(Color(0.79, 0.75, 0.90), 0.0, 0.90)
	var lav_b := _make_simple_pbr(Color(0.86, 0.82, 0.94), 0.0, 0.92)
	var blush := _make_simple_pbr(Color(0.91, 0.79, 0.86), 0.0, 0.92)
	_add_box(self, Vector3(22.0, 1.1, 0.35), Vector3(0.0, 0.55, -8.5), lav_a)
	_add_box(self, Vector3(7.6, 4.0, 0.30), Vector3(-1.8, 2.3, -9.2), lav_b)
	var disc := MeshInstance3D.new()
	var cyl := CylinderMesh.new()
	cyl.top_radius = 2.0; cyl.bottom_radius = 2.0; cyl.height = 0.22
	disc.mesh = cyl
	disc.material_override = blush
	disc.rotation_degrees = Vector3(90, 0, 0)
	disc.position = Vector3(-4.8, 4.1, -9.6)
	add_child(disc)


func _spawn_glb(path: String, parent: Node3D, pos: Vector3, rot_deg: Vector3 = Vector3.ZERO, scl: Vector3 = Vector3.ONE) -> Node3D:
	if not ResourceLoader.exists(path):
		push_warning("Missing GLB: " + path)
		return null
	var scene: PackedScene = load(path)
	if scene == null:
		return null
	var inst: Node3D = scene.instantiate()
	inst.position = pos
	inst.rotation_degrees = rot_deg
	inst.scale = scl
	parent.add_child(inst)
	return inst


func _build_pc() -> void:
	# Authentic real-life ATX desk layout: PC on RIGHT angled +24 deg inward
	# so BOTH the oiled walnut front slats AND the tempered-glass interior show in Desk view!
	_pc_group = Node3D.new()
	_pc_group.position = Vector3(2.48, 0.032, -0.35)
	_pc_group.rotation_degrees = Vector3(0.0, 24.0, 0.0)
	add_child(_pc_group)

	_case_root = Node3D.new()
	_case_root.scale = Vector3(CASE_SCALE, CASE_SCALE, CASE_SCALE)
	_case_root.rotation_degrees = Vector3(0.0, -90.0, 0.0)
	_pc_group.add_child(_case_root)

	# Real MIT-licensed ATX mid-tower case
	var case_inst := _spawn_glb("res://models/wissem/case.glb", _case_root, Vector3.ZERO)
	var anodized_mat := _make_pbr_set(
		"res://textures/pbr/anodized_dark_metal046b", "Metal046B_1K-JPG",
		Color(0.55, 0.54, 0.60), 0.78, 0.90, Vector3(2.2, 2.2, 1.0), 0.42
	)
	if case_inst:
		_prepare_case_nodes(case_inst, anodized_mat)

	# Fractal Design North signature: 10 oiled American walnut front slats + machined brass feet
	var walnut_mat := _make_pbr_set(
		"res://textures/pbr/walnut_wood067", "Wood067_1K-JPG",
		Color(0.95, 0.88, 0.82), 0.02, 0.82, Vector3(0.6, 1.8, 1.0), 0.36, 0.14
	)
	var brass_mat := _make_simple_pbr(Color(0.84, 0.68, 0.38), 0.95, 0.24)
	for i in range(10):
		var fz := -0.092 + i * 0.0205
		_add_box(_case_root, Vector3(0.011, 0.440, 0.0125), Vector3(0.228, 0.242, fz), walnut_mat)
	for fx in [-0.175, 0.175]:
		for fz in [-0.080, 0.080]:
			var foot := MeshInstance3D.new()
			var c := CylinderMesh.new()
			c.top_radius = 0.018; c.bottom_radius = 0.019; c.height = 0.014
			foot.mesh = c
			foot.position = Vector3(fx, -0.002, fz)
			foot.material_override = brass_mat
			_case_root.add_child(foot)

	# Create toggleable component mount groups in case local meter coords
	for k in ["mb", "cpu", "cooler", "ram", "nvme", "sata", "gpu", "fans", "psu", "cables"]:
		var g := Node3D.new()
		g.name = "Group_" + k
		_case_root.add_child(g)
		_part_groups[k] = g

	# Motherboard root mounted EXACTLY onto case.glb standoffs 1..9 (z = -0.0839)
	_mb_root = Node3D.new()
	_mb_root.position = Vector3(-0.0875, 0.2928, -0.0839)
	_part_groups["mb"].add_child(_mb_root)
	_spawn_glb("res://models/wissem/motherboard.glb", _mb_root, Vector3.ZERO)

	# CPU seated EXACTLY on motherboard socket loadplate (-0.0336, +0.0625)
	_spawn_glb("res://models/wissem/cpu.glb", _part_groups["cpu"], Vector3(-0.0875 - 0.0336, 0.2928 + 0.0625, -0.0805))

	# Tower Cooler mounted over CPU socket
	var cooler := _spawn_glb("res://models/wissem/cooler.glb", _part_groups["cooler"], Vector3(-0.0875 - 0.0336, 0.2928 + 0.0625, -0.0750))
	if cooler:
		_collect_rotor(cooler, "cooler_fan_rotor", Vector3.RIGHT)

	# Exact-fit MIT DDR5 DIMM sticks seated flush down inside MB A2 & B2 slots
	_spawn_glb("res://models/wissem/ram.glb", _part_groups["ram"], Vector3(-0.0875 + 0.0450, 0.2928 + 0.0585, -0.0725))
	_spawn_glb("res://models/wissem/ram.glb", _part_groups["ram"], Vector3(-0.0875 + 0.0610, 0.2928 + 0.0585, -0.0725))

	# M.2 2280 NVMe SSD seated cleanly at MB m2_screw slot
	_spawn_glb("res://models/wissem/ssd.glb", _part_groups["nvme"], Vector3(-0.0875 - 0.090, 0.2928 - 0.016, -0.0795))

	# 2.5" SATA SSD mounted neatly on top of the PSU shroud
	_spawn_glb("res://models/sata_ssd.glb", _part_groups["sata"], Vector3(0.065, 0.118, 0.045), Vector3(0, 0, 90), Vector3(0.145, 0.145, 0.145))

	# Dual-fan MIT GPU aligned with rear PCIe slot_cover_1/2
	var gpu := _spawn_glb("res://models/wissem/gpu.glb", _part_groups["gpu"], Vector3(-0.143, 0.246, -0.068))
	if gpu:
		_collect_rotor(gpu, "gpu_fan_rotor_1", Vector3.UP)
		_collect_rotor(gpu, "gpu_fan_rotor_2", Vector3.UP)

	# 5× swept 7-blade 120mm chassis fans (rear exhaust + 2× top + 3× front behind walnut slats)
	var rear_fan := _spawn_glb("res://models/wissem/fan.glb", _part_groups["fans"], Vector3(-0.209, 0.365, -0.018))
	if rear_fan: _collect_rotor(rear_fan, "fan_rotor", Vector3.RIGHT)
	for tx in [-0.075, 0.055]:
		var tf := _spawn_glb("res://models/wissem/fan.glb", _part_groups["fans"], Vector3(tx, 0.464, -0.018), Vector3(0, 0, 90))
		if tf: _collect_rotor(tf, "fan_rotor", Vector3.RIGHT)
	for fy in [0.160, 0.295, 0.420]:
		var ff := _spawn_glb("res://models/wissem/fan.glb", _part_groups["fans"], Vector3(0.205, fy, -0.018), Vector3(0, 180, 0))
		if ff: _collect_rotor(ff, "fan_rotor", Vector3.RIGHT)

	# Modular 750W 80+ Gold PSU aligned with rear switch cutout
	var psu := _spawn_glb("res://models/wissem/psu.glb", _part_groups["psu"], Vector3(-0.150, 0.052, 0.000))
	if psu: _collect_rotor(psu, "psu_fan_rotor", Vector3.UP)

	# Braided dark charcoal + muted lavender 24-pin ATX & GPU power cables w/ molded connector plugs
	var s_blk := _make_simple_pbr(Color(0.09, 0.085, 0.11), 0.08, 0.78)
	var s_pur := _make_simple_pbr(Color(0.42, 0.34, 0.68), 0.12, 0.70)
	var plug_mat := _make_simple_pbr(Color(0.06, 0.058, 0.075), 0.18, 0.52)
	_add_cable_bundle(_part_groups["cables"], [
		Vector3(0.025, 0.320, -0.069),
		Vector3(0.052, 0.320, -0.059),
		Vector3(0.060, 0.320, -0.092),
	], 6, Vector3(0, 0.0082, 0), 0.0022, s_blk, s_pur)
	_add_box(_part_groups["cables"], Vector3(0.011, 0.052, 0.012), Vector3(0.024, 0.320, -0.069), plug_mat)

	_add_cable_bundle(_part_groups["cables"], [
		Vector3(-0.044, 0.232, -0.016),
		Vector3(-0.044, 0.190, 0.014),
		Vector3(-0.044, 0.105, 0.012),
	], 4, Vector3(0.0068, 0, 0), 0.0022, s_blk, s_pur)
	_add_box(_part_groups["cables"], Vector3(0.028, 0.014, 0.016), Vector3(-0.044, 0.232, -0.016), plug_mat)


func _prepare_case_nodes(node: Node, anodized_mat: Material) -> void:
	if node is MeshInstance3D:
		var mi := node as MeshInstance3D
		if mi.name == "case_body" or mi.name == "case_panel_right":
			mi.material_override = anodized_mat
		elif mi.name == "case_glass":
			var g := StandardMaterial3D.new()
			g.albedo_color = Color(0.86, 0.85, 0.94, 0.11)
			g.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
			g.roughness = 0.04
			g.metallic = 0.24
			g.cull_mode = BaseMaterial3D.CULL_DISABLED
			mi.material_override = g
			_glass_nodes.append(mi)
			_glass_base_z = mi.position.z
		elif mi.name == "case_power_led":
			_pwr_led_mat = StandardMaterial3D.new()
			_pwr_led_mat.albedo_color = Color(0.50, 0.40, 0.88)
			_pwr_led_mat.emission_enabled = true
			_pwr_led_mat.emission = Color(0.50, 0.40, 0.88)
			_pwr_led_mat.emission_energy_multiplier = 1.6
			mi.material_override = _pwr_led_mat
		elif mi.name == "case_power_button":
			mi.material_override = _make_simple_pbr(Color(0.84, 0.68, 0.38), 0.95, 0.22)
		elif mi.name == "slot_cover_1" or mi.name == "slot_cover_2":
			mi.visible = false
	for c in node.get_children():
		_prepare_case_nodes(c, anodized_mat)


func _collect_rotor(node: Node, target_name: String, axis: Vector3) -> void:
	if node.name == target_name and node is Node3D:
		_spin_rotors.append({"node": node, "axis": axis})
	for c in node.get_children():
		_collect_rotor(c, target_name, axis)


func _add_cable_bundle(parent: Node3D, pts: Array, strands: int, step: Vector3, radius: float, mat_a: Material, mat_b: Material) -> void:
	for s in range(strands):
		var off := step * (float(s) - float(strands - 1) * 0.5)
		var mat := mat_b if (s == 1 or s == 3) else mat_a
		for i in range(pts.size() - 1):
			var p0: Vector3 = pts[i] + off
			var p1: Vector3 = pts[i + 1] + off
			var d := p1 - p0
			if d.length() < 0.0005:
				continue
			var seg := MeshInstance3D.new()
			var c := CylinderMesh.new()
			c.top_radius = radius; c.bottom_radius = radius; c.height = d.length()
			seg.mesh = c
			seg.material_override = mat
			seg.position = (p0 + p1) * 0.5
			parent.add_child(seg)
			if absf(d.normalized().dot(Vector3.UP)) < 0.98:
				var up := Vector3.UP
				var world_p1 := parent.to_global(p1)
				seg.look_at(world_p1, up)
				seg.rotate_object_local(Vector3.RIGHT, PI * 0.5)


func _build_peripherals() -> void:
	_mon_group = Node3D.new()
	_mon_group.position = Vector3(-1.35, 0.030, -1.10)
	add_child(_mon_group)
	_spawn_glb("res://models/monitor_shell.glb", _mon_group, Vector3.ZERO)

	var bezel := _make_simple_pbr(Color(0.08, 0.075, 0.10), 0.28, 0.36)
	_add_box(_mon_group, Vector3(3.38, 0.08, 0.06), Vector3(0, 2.77, 0.062), bezel)
	_add_box(_mon_group, Vector3(3.38, 0.11, 0.06), Vector3(0, 0.775, 0.062), bezel)
	_add_box(_mon_group, Vector3(0.075, 1.90, 0.06), Vector3(-1.655, 1.78, 0.062), bezel)
	_add_box(_mon_group, Vector3(0.075, 1.90, 0.06), Vector3(1.655, 1.78, 0.062), bezel)

	var img := Image.create(640, 360, false, Image.FORMAT_RGBA8)
	img.fill(Color(0.055, 0.052, 0.082))
	_screen_tex = ImageTexture.create_from_image(img)

	_mon_mat = StandardMaterial3D.new()
	_mon_mat.albedo_texture = _screen_tex
	_mon_mat.emission_enabled = true
	_mon_mat.emission_texture = _screen_tex
	_mon_mat.emission_energy_multiplier = 0.72
	_mon_mat.roughness = 0.72
	_mon_mat.metallic = 0.0
	_mon_screen = MeshInstance3D.new()
	var q := QuadMesh.new()
	q.size = Vector2(3.24, 1.90)
	_mon_screen.mesh = q
	_mon_screen.material_override = _mon_mat
	_mon_screen.position = Vector3(0, 1.78, 0.058)
	_mon_group.add_child(_mon_screen)

	_mon_led_mat = StandardMaterial3D.new()
	_mon_led_mat.albedo_color = Color(0.50, 0.40, 0.88)
	_mon_led_mat.emission_enabled = true
	_mon_led_mat.emission = Color(0.50, 0.40, 0.88)
	_add_box(_mon_group, Vector3(0.11, 0.015, 0.01), Vector3(1.22, 0.77, 0.096), _mon_led_mat)

	_spawn_glb("res://models/keyboard.glb", self, Vector3(-1.35, 0.030, 1.05))
	_spawn_glb("res://models/mouse.glb", self, Vector3(0.45, 0.030, 1.08))
	_spawn_glb("res://models/router_wifi6e.glb", self, Vector3(-3.55, 0.030, -1.15))


func _sync_state() -> void:
	for k in _part_groups.keys():
		_part_groups[k].visible = _parts.get(k, true)
	var lit := _powered_on and _post_error == ""
	_case_light.light_energy = 1.95 if lit else 0.0
	_screen_light.light_energy = 0.0
	var pwr_col := Color(0.86, 0.34, 0.32) if _post_error != "" else (Color(0.52, 0.42, 0.90) if _powered_on else Color(0.45, 0.43, 0.52))
	if _pwr_led_mat:
		_pwr_led_mat.albedo_color = pwr_col
		_pwr_led_mat.emission = pwr_col
	if _mon_led_mat:
		_mon_led_mat.albedo_color = pwr_col
		_mon_led_mat.emission = pwr_col


func _apply_preset(name: String, instant: bool = false) -> void:
	if not PRESETS.has(name):
		return
	var p: Dictionary = PRESETS[name]
	_goal_target = p["target"]
	var off: Vector3 = p["pos"] - p["target"]
	_goal_dist = off.length()
	_goal_yaw = atan2(off.x, off.z)
	_goal_pitch = clampf(asin(off.y / maxf(_goal_dist, 0.01)), -0.10, 1.15)
	_goal_fov = p["fov"]
	if instant:
		_target = _goal_target
		_orbit_dist = _goal_dist
		_orbit_yaw = _goal_yaw
		_orbit_pitch = _goal_pitch
		_camera.fov = _goal_fov


func _process(delta: float) -> void:
	var t := clampf(delta * 8.0, 0.0, 1.0)
	_target = _target.lerp(_goal_target, t)
	_orbit_dist = lerpf(_orbit_dist, _goal_dist, t)
	_orbit_yaw = lerp_angle(_orbit_yaw, _goal_yaw, t)
	_orbit_pitch = lerpf(_orbit_pitch, _goal_pitch, t)
	_camera.fov = lerpf(_camera.fov, _goal_fov, t)

	var cp := cos(_orbit_pitch)
	var cam_pos := _target + Vector3(sin(_orbit_yaw) * cp, sin(_orbit_pitch), cos(_orbit_yaw) * cp) * _orbit_dist
	_camera.global_position = cam_pos
	_camera.look_at(_target, Vector3.UP)

	for g in _glass_nodes:
		var gz := _glass_base_z + (0.14 if _panel_open else 0.0)
		g.position.z = lerpf(g.position.z, gz, t)
		g.visible = (not _panel_open) or (g.position.z < _glass_base_z + 0.11)

	var want_spd := 12.0 if (_powered_on and _post_error == "") else 0.0
	_fan_speed = lerpf(_fan_speed, want_spd, clampf(delta * 2.5, 0.0, 1.0))
	if _fan_speed > 0.05:
		for item in _spin_rotors:
			var n: Node3D = item["node"]
			var ax: Vector3 = item["axis"]
			n.rotate_object_local(ax, _fan_speed * delta)


func _unhandled_input(event: InputEvent) -> void:
	if event is InputEventMouseButton:
		var mb := event as InputEventMouseButton
		if mb.button_index == MOUSE_BUTTON_LEFT:
			_dragging = mb.pressed
			_last_mouse = mb.position
		elif mb.button_index == MOUSE_BUTTON_WHEEL_UP and mb.pressed:
			_goal_dist = clampf(_goal_dist * 0.90, 1.5, 12.0)
		elif mb.button_index == MOUSE_BUTTON_WHEEL_DOWN and mb.pressed:
			_goal_dist = clampf(_goal_dist * 1.10, 1.5, 12.0)
	elif event is InputEventMouseMotion and _dragging and not _mouse_mode:
		var mm := event as InputEventMouseMotion
		var d := mm.position - _last_mouse
		_last_mouse = mm.position
		_goal_yaw -= d.x * 0.0065
		_goal_pitch = clampf(_goal_pitch + d.y * 0.0055, -0.10, 1.15)


func _setup_js_bridge() -> void:
	if not OS.has_feature("web"):
		return
	var win := JavaScriptBridge.get_interface("window")
	if win == null:
		return
	var cb_cam := JavaScriptBridge.create_callback(func(args):
		if args.size() > 0:
			_apply_preset(str(args[0]), args.size() > 1 and bool(args[1]))
	)
	var cb_part := JavaScriptBridge.create_callback(func(args):
		if args.size() >= 2:
			_parts[str(args[0])] = bool(args[1])
			_sync_state()
	)
	var cb_panel := JavaScriptBridge.create_callback(func(args):
		_panel_open = bool(args[0]) if args.size() > 0 else not _panel_open
	)
	var cb_power := JavaScriptBridge.create_callback(func(args):
		_powered_on = bool(args[0]) if args.size() > 0 else not _powered_on
		_post_error = str(args[1]) if args.size() > 1 else ""
		_sync_state()
	)
	var cb_frame := JavaScriptBridge.create_callback(func(args):
		if args.size() > 0:
			var raw := Marshalls.base64_to_raw(str(args[0]))
			var img := Image.new()
			if img.load_jpg_from_buffer(raw) == OK or img.load_png_from_buffer(raw) == OK:
				_screen_tex = ImageTexture.create_from_image(img)
				_mon_mat.albedo_texture = _screen_tex
				_mon_mat.emission_texture = _screen_tex
	)
	_js_callbacks = [cb_cam, cb_part, cb_panel, cb_power, cb_frame]
	win.godotSetCamera = cb_cam
	win.godotSetPart = cb_part
	win.godotSetPanel = cb_panel
	win.godotSetPower = cb_power
	win.godotUpdateFrame = cb_frame


func _notify_host_stage(stage: String) -> void:
	if not OS.has_feature("web"):
		return
	JavaScriptBridge.eval("if (window.IsoBoxWorkshopBridge && window.IsoBoxWorkshopBridge.reportStage) window.IsoBoxWorkshopBridge.reportStage('" + stage + "');")
