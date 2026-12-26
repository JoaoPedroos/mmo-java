class_name WorldBuilder
extends Node3D

## Constroi o mundo medieval 3D estilo Lineage 2 / Shaiya / Avatara no Godot 4:
## - Iluminacao solar real com sombras suaves, ceu procedural, neblina atmosferica e Bloom (ACES Filmic)
## - Terreno esculpido com vale plano (-40..+40) cercado por montanhas
## - Vila Medieval Murada, Forja com luz de brasa viva + particulas de faisca, Mina de Aco Sombrio
##   com cristais luminosos e Arena em Ruinas do Rei Goblin com braseiros flamejantes.

var _flicker_lights: Array[Dictionary] = []
var _time: float = 0.0
var _mat_cache: Dictionary = {}


func build_world() -> void:
	_setup_sky_and_lighting()
	_build_sculpted_terrain()
	_build_medieval_village()
	_build_darksteel_mine()
	_build_boss_ruins_arena()
	_build_forest_and_rocks()


func _process(delta: float) -> void:
	_time += delta
	for entry in _flicker_lights:
		var light: OmniLight3D = entry["light"]
		var base_energy: float = entry["base"]
		var phase: float = entry["phase"]
		light.light_energy = base_energy + sin(_time * 8.5 + phase) * 0.35 + sin(_time * 17.3 + phase) * 0.18


func _setup_sky_and_lighting() -> void:
	# Ceu crepuscular-dourado estilo Lineage 2 / Shaiya
	var sky_mat := ProceduralSkyMaterial.new()
	sky_mat.sky_top_color = Color(0.14, 0.24, 0.44)
	sky_mat.sky_horizon_color = Color(0.58, 0.56, 0.62)
	sky_mat.ground_bottom_color = Color(0.10, 0.12, 0.14)
	sky_mat.ground_horizon_color = Color(0.36, 0.38, 0.42)
	sky_mat.sun_angle_max = 22.0
	sky_mat.sun_curve = 0.12

	var sky := Sky.new()
	sky.sky_material = sky_mat

	var env := Environment.new()
	env.background_mode = Environment.BG_SKY
	env.sky = sky
	env.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
	env.ambient_light_energy = 0.55
	env.tonemap_mode = Environment.TONE_MAPPER_ACES
	env.tonemap_exposure = 1.08
	env.glow_enabled = true
	env.glow_intensity = 0.45
	env.glow_bloom = 0.18
	env.glow_hdr_threshold = 0.92
	env.fog_enabled = true
	env.fog_light_color = Color(0.52, 0.55, 0.64)
	env.fog_density = 0.0085
	env.fog_sky_affect = 0.35

	var world_env := WorldEnvironment.new()
	world_env.name = "WorldEnvironment"
	world_env.environment = env
	add_child(world_env)

	# Sol dourado com sombras reais suaves (DirectionalLight3D)
	var sun := DirectionalLight3D.new()
	sun.name = "SunLight"
	sun.light_color = Color(1.0, 0.93, 0.80)
	sun.light_energy = 1.65
	sun.shadow_enabled = true
	sun.shadow_bias = 0.04
	sun.shadow_blur = 1.8
	sun.rotation_degrees = Vector3(-42.0, 36.0, 0.0)
	add_child(sun)


func _get_pbr_material(tex_name: String, uv_scale: Vector3 = Vector3.ONE, roughness: float = 0.88, metallic: float = 0.04) -> StandardMaterial3D:
	var key := "%s_%s_%.2f_%.2f" % [tex_name, str(uv_scale), roughness, metallic]
	if _mat_cache.has(key):
		return _mat_cache[key]
	var mat := StandardMaterial3D.new()
	var path := "res://assets/textures/%s" % tex_name
	if ResourceLoader.exists(path):
		mat.albedo_texture = load(path)
	mat.uv1_scale = uv_scale
	mat.roughness = roughness
	mat.metallic = metallic
	_mat_cache[key] = mat
	return mat


func _build_sculpted_terrain() -> void:
	var half := 68.0
	var grid := 56
	var step := (half * 2.0) / float(grid)

	var st := SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)

	for iz in range(grid):
		for ix in range(grid):
			var x0 := -half + ix * step
			var x1 := x0 + step
			var z0 := -half + iz * step
			var z1 := z0 + step

			var p00 := Vector3(x0, _terrain_y(x0, z0), z0)
			var p10 := Vector3(x1, _terrain_y(x1, z0), z0)
			var p11 := Vector3(x1, _terrain_y(x1, z1), z1)
			var p01 := Vector3(x0, _terrain_y(x0, z1), z1)

			var u0 := (x0 + 56.0) / 112.0
			var u1 := (x1 + 56.0) / 112.0
			var v0 := (z0 + 56.0) / 112.0
			var v1 := (z1 + 56.0) / 112.0

			st.set_uv(Vector2(u0, v0)); st.add_vertex(p00)
			st.set_uv(Vector2(u1, v0)); st.add_vertex(p10)
			st.set_uv(Vector2(u1, v1)); st.add_vertex(p11)

			st.set_uv(Vector2(u0, v0)); st.add_vertex(p00)
			st.set_uv(Vector2(u1, v1)); st.add_vertex(p11)
			st.set_uv(Vector2(u0, v1)); st.add_vertex(p01)

	st.generate_normals()
	var mesh := st.commit()

	var terrain := MeshInstance3D.new()
	terrain.name = "Terrain"
	terrain.mesh = mesh
	terrain.material_override = _get_pbr_material("terrain_splatmap.jpg", Vector3.ONE, 0.94, 0.0)
	add_child(terrain)

	# Colisor plano para raycast preciso de Click-to-Move
	var body := StaticBody3D.new()
	body.name = "GroundCollider"
	body.collision_layer = 1
	var col := CollisionShape3D.new()
	var shape := BoxShape3D.new()
	shape.size = Vector3(120.0, 0.4, 120.0)
	col.shape = shape
	col.position = Vector3(0.0, -0.2, 0.0)
	body.add_child(col)
	add_child(body)


static func _terrain_y(x: float, z: float) -> float:
	var edge := maxf(absf(x), absf(z))
	if edge <= 40.5:
		return 0.0
	var t := (edge - 40.5) / 27.5
	var ridge := 0.65 + 0.35 * sin(x * 0.16) * cos(z * 0.16) + 0.18 * sin((x + z) * 0.25)
	return (t * t) * 14.5 * ridge


func _build_medieval_village() -> void:
	# Oficina da Forja atras do NPC Ferreiro (-4, -4)
	_create_blacksmith_forge(Vector3(-7.2, 0.0, -6.9), 0.78)

	# Taverna Medieval (Sul da Praca)
	_create_medieval_house(Vector3(-1.8, 0.0, 9.8), Vector3(6.8, 4.6, 4.6), PI, "roof_shingles.jpg")
	# Catedral / Salao da Guilda (Norte da Praca)
	_create_medieval_house(Vector3(0.8, 0.0, -10.2), Vector3(6.2, 5.2, 4.4), 0.0, "slate_roof.jpg")
	# Casa do Mercador (Sudeste)
	_create_medieval_house(Vector3(5.8, 0.0, 9.6), Vector3(4.8, 3.4, 3.8), PI + 0.35, "roof_shingles.jpg")

	# Barracas do Mercado Global (Leste da Praca)
	_create_market_stall(Vector3(6.0, 0.0, 3.6), -1.15, Color(0.72, 0.18, 0.16))
	_create_market_stall(Vector3(6.2, 0.0, -5.4), -0.58, Color(0.18, 0.34, 0.68))

	# Muralhas de Pedra & 4 Torres de Vigia com telhados conicos de ardosia
	_create_watchtower(Vector3(10.0, 0.0, -5.0), 7.4, 2.0)
	_create_watchtower(Vector3(10.0, 0.0, 2.2), 7.4, 2.0)
	_create_watchtower(Vector3(-12.8, 0.0, -13.6), 8.0, 2.2)
	_create_watchtower(Vector3(-12.8, 0.0, 13.6), 7.8, 2.1)
	_create_watchtower(Vector3(10.0, 0.0, 13.6), 7.6, 2.1)

	# Arco do Portao Leste
	_add_box(Vector3(10.0, 5.0, -1.4), Vector3(1.6, 1.4, 6.2), 0.0, _get_pbr_material("castle_stone.jpg", Vector3(2.0, 0.7, 1.0)))

	# Segmentos de Muralha
	_create_wall_segment(Vector3(-12.2, 0.0, -13.6), Vector3(5.0, 0.0, -13.6))
	_create_wall_segment(Vector3(5.0, 0.0, -13.6), Vector3(9.8, 0.0, -5.5))
	_create_wall_segment(Vector3(10.0, 0.0, 2.8), Vector3(10.0, 0.0, 13.0))
	_create_wall_segment(Vector3(-12.2, 0.0, 13.6), Vector3(-2.4, 0.0, 13.6))
	_create_wall_segment(Vector3(3.2, 0.0, 13.6), Vector3(9.5, 0.0, 13.6))
	_create_wall_segment(Vector3(-12.8, 0.0, -13.0), Vector3(-12.8, 0.0, -5.0))
	_create_wall_segment(Vector3(-12.8, 0.0, 4.8), Vector3(-12.8, 0.0, 13.0))

	# Lampioes de rua com luz quente real iluminando a Praca Medieval
	for pos in [
		Vector3(3.5, 0.0, -3.5),
		Vector3(-3.5, 0.0, 3.5),
		Vector3(8.2, 0.0, -3.4),
		Vector3(8.2, 0.0, 0.8),
	]:
		_create_lantern(pos)


func _create_medieval_house(pos: Vector3, size: Vector3, yaw: float, roof_tex: String) -> void:
	var root := Node3D.new()
	root.position = pos
	root.rotation.y = yaw
	add_child(root)

	# Base de pedra
	_add_box_to(root, Vector3(0.0, 0.45, 0.0), Vector3(size.x + 0.3, 0.9, size.z + 0.3),
		_get_pbr_material("castle_stone.jpg", Vector3(size.x * 0.4, 0.5, 1.0)))
	# Paredes enxaimel
	var wall_h := size.y - 0.9
	_add_box_to(root, Vector3(0.0, 0.9 + wall_h * 0.5, 0.0), Vector3(size.x, wall_h, size.z),
		_get_pbr_material("timber_wall.jpg", Vector3(size.x * 0.35, wall_h * 0.35, 1.0)))

	# Telhado medieval inclinado (prisma triangular)
	var roof_mesh := PrismMesh.new()
	roof_mesh.size = Vector3(size.z + 0.9, 2.4, size.x + 0.9)
	var roof := MeshInstance3D.new()
	roof.mesh = roof_mesh
	roof.position = Vector3(0.0, size.y + 1.15, 0.0)
	roof.rotation.y = PI * 0.5
	roof.material_override = _get_pbr_material(roof_tex, Vector3(2.2, 2.0, 1.0), 0.82)
	root.add_child(roof)

	# Janelas iluminadas quentes (emissao dourada!)
	var win_mat := StandardMaterial3D.new()
	win_mat.albedo_color = Color(1.0, 0.80, 0.38)
	win_mat.emission_enabled = true
	win_mat.emission = Color(1.0, 0.68, 0.22)
	win_mat.emission_energy_multiplier = 1.65
	for wx in [-size.x * 0.28, size.x * 0.28]:
		_add_box_to(root, Vector3(wx, 2.2, size.z * 0.5 + 0.06), Vector3(0.85, 0.95, 0.12), win_mat)
		_add_box_to(root, Vector3(wx, 2.2, -size.z * 0.5 - 0.06), Vector3(0.85, 0.95, 0.12), win_mat)

	# Porta de carvalho
	_add_box_to(root, Vector3(0.0, 1.85, size.z * 0.5 + 0.08), Vector3(1.15, 1.9, 0.14),
		_get_pbr_material("wood_planks.jpg", Vector3(1.0, 1.2, 1.0)))


func _create_blacksmith_forge(pos: Vector3, yaw: float) -> void:
	var root := Node3D.new()
	root.position = pos
	root.rotation.y = yaw
	add_child(root)

	var stone := _get_pbr_material("castle_stone.jpg", Vector3(1.6, 1.2, 1.0))
	var wood := _get_pbr_material("wood_planks.jpg", Vector3(1.0, 1.0, 1.0))

	_add_box_to(root, Vector3(0.0, 0.15, 0.0), Vector3(5.6, 0.3, 4.4), _get_pbr_material("cobblestone.jpg", Vector3(2.0, 2.0, 1.0)))
	_add_box_to(root, Vector3(0.0, 1.7, -1.9), Vector3(5.4, 3.2, 0.55), stone)
	_add_box_to(root, Vector3(-2.4, 1.7, -0.2), Vector3(0.55, 3.2, 3.4), stone)
	for px in [-2.2, 0.0, 2.2]:
		_add_box_to(root, Vector3(px, 1.7, 1.8), Vector3(0.32, 3.4, 0.32), wood)

	var roof_mesh := PrismMesh.new()
	roof_mesh.size = Vector3(4.9, 1.7, 5.9)
	var roof := MeshInstance3D.new()
	roof.mesh = roof_mesh
	roof.position = Vector3(0.0, 4.15, 0.0)
	roof.rotation.y = PI * 0.5
	roof.material_override = _get_pbr_material("roof_shingles.jpg", Vector3(2.2, 1.8, 1.0))
	root.add_child(roof)

	# Fornalha acesa + Chamine alta + Luz de fogo viva + Faiscas GPUParticles3D
	_add_box_to(root, Vector3(-1.1, 1.1, -0.9), Vector3(2.0, 2.0, 1.5), stone)
	_add_box_to(root, Vector3(-1.1, 4.1, -0.9), Vector3(1.3, 4.5, 1.2), stone)

	var ember_mat := StandardMaterial3D.new()
	ember_mat.albedo_color = Color(1.0, 0.42, 0.08)
	ember_mat.emission_enabled = true
	ember_mat.emission = Color(1.0, 0.48, 0.10)
	ember_mat.emission_energy_multiplier = 3.2
	_add_box_to(root, Vector3(-1.1, 1.15, -0.14), Vector3(1.25, 0.85, 0.25), ember_mat)

	var fire_light := OmniLight3D.new()
	fire_light.position = Vector3(-1.1, 1.4, 0.35)
	fire_light.light_color = Color(1.0, 0.55, 0.18)
	fire_light.light_energy = 2.8
	fire_light.omni_range = 10.5
	root.add_child(fire_light)
	_flicker_lights.append({"light": fire_light, "base": 2.8, "phase": 0.4})

	_add_fire_particles(root, Vector3(-1.1, 1.25, 0.05), Color(1.0, 0.55, 0.15), 24)

	# Bigorna de ferro
	var iron := StandardMaterial3D.new()
	iron.albedo_color = Color(0.24, 0.26, 0.30)
	iron.metallic = 0.78
	iron.roughness = 0.35
	_add_box_to(root, Vector3(1.2, 0.65, 0.7), Vector3(0.6, 0.7, 0.5), wood)
	_add_box_to(root, Vector3(1.2, 1.15, 0.7), Vector3(1.0, 0.32, 0.46), iron)


func _create_market_stall(pos: Vector3, yaw: float, cloth_color: Color) -> void:
	var root := Node3D.new()
	root.position = pos
	root.rotation.y = yaw
	add_child(root)
	var wood := _get_pbr_material("wood_planks.jpg")
	_add_box_to(root, Vector3(0.0, 0.55, 0.0), Vector3(3.1, 1.1, 1.3), wood)
	for sx in [-1.4, 1.4]:
		_add_box_to(root, Vector3(sx, 1.35, -0.55), Vector3(0.16, 2.7, 0.16), wood)
		_add_box_to(root, Vector3(sx, 1.20, 0.55), Vector3(0.16, 2.4, 0.16), wood)
	var cloth := StandardMaterial3D.new()
	cloth.albedo_color = cloth_color
	cloth.roughness = 0.9
	var canopy := MeshInstance3D.new()
	var bm := BoxMesh.new()
	bm.size = Vector3(3.4, 0.14, 1.9)
	canopy.mesh = bm
	canopy.position = Vector3(0.0, 2.6, 0.05)
	canopy.rotation_degrees.x = 12.0
	canopy.material_override = cloth
	root.add_child(canopy)


func _create_watchtower(pos: Vector3, height: float, radius: float) -> void:
	var root := Node3D.new()
	root.position = pos
	add_child(root)
	var cyl := CylinderMesh.new()
	cyl.top_radius = radius * 0.95
	cyl.bottom_radius = radius * 1.12
	cyl.height = height
	cyl.radial_segments = 10
	var tower := MeshInstance3D.new()
	tower.mesh = cyl
	tower.position = Vector3(0.0, height * 0.5, 0.0)
	tower.material_override = _get_pbr_material("castle_stone.jpg", Vector3(3.2, 2.2, 1.0))
	root.add_child(tower)

	var spire := CylinderMesh.new()
	spire.top_radius = 0.05
	spire.bottom_radius = radius * 1.32
	spire.height = 3.8
	spire.radial_segments = 10
	var roof := MeshInstance3D.new()
	roof.mesh = spire
	roof.position = Vector3(0.0, height + 1.85, 0.0)
	roof.material_override = _get_pbr_material("slate_roof.jpg", Vector3(3.0, 2.0, 1.0), 0.78)
	root.add_child(roof)


func _create_wall_segment(a: Vector3, b: Vector3) -> void:
	var diff := b - a
	var length := diff.length()
	if length < 0.5:
		return
	var mid := (a + b) * 0.5
	var yaw := atan2(-diff.z, diff.x)
	_add_box(Vector3(mid.x, 2.1, mid.z), Vector3(length, 4.2, 1.25), yaw,
		_get_pbr_material("castle_stone.jpg", Vector3(length * 0.35, 1.2, 1.0)))


func _create_lantern(pos: Vector3) -> void:
	var root := Node3D.new()
	root.position = pos
	add_child(root)
	_add_box_to(root, Vector3(0.0, 1.5, 0.0), Vector3(0.18, 3.0, 0.18), _get_pbr_material("wood_planks.jpg"))
	var glow := StandardMaterial3D.new()
	glow.albedo_color = Color(1.0, 0.82, 0.38)
	glow.emission_enabled = true
	glow.emission = Color(1.0, 0.70, 0.25)
	glow.emission_energy_multiplier = 3.0
	_add_box_to(root, Vector3(0.0, 3.1, 0.0), Vector3(0.32, 0.42, 0.32), glow)
	var light := OmniLight3D.new()
	light.position = Vector3(0.0, 3.1, 0.0)
	light.light_color = Color(1.0, 0.76, 0.42)
	light.light_energy = 1.4
	light.omni_range = 9.0
	root.add_child(light)
	_flicker_lights.append({"light": light, "base": 1.4, "phase": pos.x * 0.7 + pos.z})


func _build_darksteel_mine() -> void:
	var root := Node3D.new()
	root.position = Vector3(-23.5, 0.0, -1.5)
	root.rotation.y = PI * 0.5
	add_child(root)

	var rock_mat := _get_pbr_material("dark_ruins.jpg", Vector3(2.5, 2.0, 1.0))
	var wood := _get_pbr_material("wood_planks.jpg")

	# Rocha da mina
	var hill := SphereMesh.new()
	hill.radius = 5.4
	hill.height = 7.6
	hill.radial_segments = 10
	hill.rings = 5
	var hm := MeshInstance3D.new()
	hm.mesh = hill
	hm.position = Vector3(0.0, 2.2, -3.2)
	hm.material_override = rock_mat
	root.add_child(hm)

	# Portal de madeira da mina
	for lx in [-1.8, 1.8]:
		_add_box_to(root, Vector3(lx, 1.9, 1.4), Vector3(0.42, 3.8, 0.42), wood)
	_add_box_to(root, Vector3(0.0, 3.7, 1.4), Vector3(4.3, 0.45, 0.55), wood)

	# Cristais de Aco Sombrio com emissao roxo-azul + OmniLight3D
	var crystal_mat := StandardMaterial3D.new()
	crystal_mat.albedo_color = Color(0.45, 0.34, 0.96)
	crystal_mat.emission_enabled = true
	crystal_mat.emission = Color(0.42, 0.35, 1.0)
	crystal_mat.emission_energy_multiplier = 2.6
	crystal_mat.metallic = 0.5
	crystal_mat.roughness = 0.2

	for cp in [Vector3(-2.8, 1.0, 2.0), Vector3(2.7, 0.9, 1.8), Vector3(-3.3, 0.7, 2.8)]:
		var cm := CylinderMesh.new()
		cm.top_radius = 0.04
		cm.bottom_radius = 0.48
		cm.height = 2.0
		cm.radial_segments = 5
		var ci := MeshInstance3D.new()
		ci.mesh = cm
		ci.position = cp
		ci.material_override = crystal_mat
		root.add_child(ci)

	var mine_light := OmniLight3D.new()
	mine_light.position = Vector3(0.0, 2.2, 2.6)
	mine_light.light_color = Color(0.52, 0.44, 1.0)
	mine_light.light_energy = 2.2
	mine_light.omni_range = 12.0
	root.add_child(mine_light)


func _build_boss_ruins_arena() -> void:
	var center := Vector3(24.0, 0.0, -22.0)
	var radius := 9.8
	var entrance_ang := atan2(22.0, -24.0)
	var ruin_mat := _get_pbr_material("dark_ruins.jpg", Vector3(1.5, 2.2, 1.0), 0.9)

	for i in range(9):
		var ang := entrance_ang + 0.48 + (TAU - 0.96) * (float(i) / 8.0)
		var px := center.x + cos(ang) * radius
		var pz := center.z + sin(ang) * radius
		var h := 3.4 if (i == 2 or i == 6) else 6.4

		var col_mesh := CylinderMesh.new()
		col_mesh.top_radius = 0.58
		col_mesh.bottom_radius = 0.68
		col_mesh.height = h
		col_mesh.radial_segments = 8
		var col := MeshInstance3D.new()
		col.mesh = col_mesh
		col.position = Vector3(px, h * 0.5, pz)
		col.material_override = ruin_mat
		add_child(col)

	# 4 Braseiros flamejantes na entrada e interior da Arena do Rei Goblin
	for offset: float in [-0.45, 0.45, 2.35, -2.35]:
		var ang: float = entrance_ang + offset
		var r_b: float = (radius + 0.2) if absf(offset) < 1.0 else (radius - 1.5)
		var bx: float = center.x + cos(ang) * r_b
		var bz: float = center.z + sin(ang) * r_b
		_add_box(Vector3(bx, 0.85, bz), Vector3(1.1, 1.7, 1.1), -ang, ruin_mat)
		_add_fire_particles(self, Vector3(bx, 1.85, bz), Color(1.0, 0.34, 0.10), 28)

		var bl := OmniLight3D.new()
		bl.position = Vector3(bx, 2.4, bz)
		bl.light_color = Color(1.0, 0.42, 0.14)
		bl.light_energy = 2.8
		bl.omni_range = 13.0
		add_child(bl)
		_flicker_lights.append({"light": bl, "base": 2.8, "phase": offset * 3.0})


func _build_forest_and_rocks() -> void:
	var bark := _get_pbr_material("tree_bark.jpg", Vector3(1.0, 2.0, 1.0), 0.92)
	var foliage := _get_pbr_material("pine_foliage.jpg", Vector3(2.0, 2.0, 1.0), 0.88)
	var rock_mat := _get_pbr_material("dark_ruins.jpg", Vector3(1.5, 1.5, 1.0), 0.95)

	var tree_coords := [
		Vector3(-16.5, 0, -16.5), Vector3(-9.5, 0, -21.0), Vector3(-2.5, 0, -23.0),
		Vector3(6.0, 0, -25.0), Vector3(12.0, 0, -27.0), Vector3(-22.0, 0, -20.5),
		Vector3(-29.0, 0, -15.5), Vector3(-19.5, 0, 15.0), Vector3(-15.5, 0, 19.5),
		Vector3(-27.0, 0, 14.0), Vector3(-29.5, 0, 4.5), Vector3(-29.0, 0, -8.5),
		Vector3(-8.5, 0, 21.0), Vector3(-2.5, 0, 22.0), Vector3(6.5, 0, 20.5),
		Vector3(14.5, 0, 19.5), Vector3(22.0, 0, 15.5), Vector3(27.5, 0, 11.5),
		Vector3(30.0, 0, 2.0), Vector3(32.0, 0, -5.5), Vector3(33.0, 0, -13.5),
		Vector3(36.0, 0, -24.5), Vector3(34.5, 0, -32.5), Vector3(24.5, 0, -35.5),
		Vector3(15.5, 0, -33.5), Vector3(9.5, 0, -18.0), Vector3(18.5, 0, 11.5),
	]

	for i in range(tree_coords.size()):
		var p: Vector3 = tree_coords[i]
		var sc := 0.95 + float(i % 4) * 0.14
		var t_root := Node3D.new()
		t_root.position = p
		add_child(t_root)

		var tr := CylinderMesh.new()
		tr.top_radius = 0.22 * sc
		tr.bottom_radius = 0.42 * sc
		tr.height = 3.0 * sc
		tr.radial_segments = 7
		var ti := MeshInstance3D.new()
		ti.mesh = tr
		ti.position = Vector3(0.0, 1.5 * sc, 0.0)
		ti.material_override = bark
		t_root.add_child(ti)

		for tier in range(3):
			var cone := CylinderMesh.new()
			cone.top_radius = 0.06
			cone.bottom_radius = (2.1 - tier * 0.45) * sc
			cone.height = (2.6 - tier * 0.25) * sc
			cone.radial_segments = 8
			var ci := MeshInstance3D.new()
			ci.mesh = cone
			ci.position = Vector3(0.0, (2.8 + tier * 1.35) * sc, 0.0)
			ci.material_override = foliage
			t_root.add_child(ci)

	for rp in [Vector3(-20.5, 0.8, -11.5), Vector3(-18.5, 0.7, 9.5), Vector3(28.5, 0.8, 6.5), Vector3(28.5, 0.7, -9.5)]:
		var sm := SphereMesh.new()
		sm.radius = 2.2
		sm.height = 2.8
		sm.radial_segments = 7
		sm.rings = 4
		var ri := MeshInstance3D.new()
		ri.mesh = sm
		ri.position = rp
		ri.material_override = rock_mat
		add_child(ri)


func _add_fire_particles(parent: Node3D, pos: Vector3, col: Color, amount: int) -> void:
	var particles := GPUParticles3D.new()
	particles.position = pos
	particles.amount = amount
	particles.lifetime = 0.95
	particles.preprocess = 0.4

	var pm := ParticleProcessMaterial.new()
	pm.direction = Vector3(0.0, 1.0, 0.0)
	pm.spread = 24.0
	pm.initial_velocity_min = 1.1
	pm.initial_velocity_max = 2.4
	pm.gravity = Vector3(0.0, 0.6, 0.0)
	pm.scale_min = 0.14
	pm.scale_max = 0.34
	pm.color = col
	particles.process_material = pm

	var quad := SphereMesh.new()
	quad.radius = 0.14
	quad.height = 0.28
	quad.radial_segments = 6
	quad.rings = 3
	var mat := StandardMaterial3D.new()
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	mat.albedo_color = col
	mat.emission_enabled = true
	mat.emission = col
	mat.emission_energy_multiplier = 2.8
	quad.material = mat
	particles.draw_pass_1 = quad
	parent.add_child(particles)


func _add_box(pos: Vector3, size: Vector3, yaw: float, mat: Material) -> void:
	var mi := MeshInstance3D.new()
	var bm := BoxMesh.new()
	bm.size = size
	mi.mesh = bm
	mi.position = pos
	mi.rotation.y = yaw
	mi.material_override = mat
	add_child(mi)


func _add_box_to(parent: Node3D, pos: Vector3, size: Vector3, mat: Material) -> void:
	var mi := MeshInstance3D.new()
	var bm := BoxMesh.new()
	bm.size = size
	mi.mesh = bm
	mi.position = pos
	mi.material_override = mat
	parent.add_child(mi)
