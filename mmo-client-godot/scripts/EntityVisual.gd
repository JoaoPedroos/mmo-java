class_name EntityVisual
extends Node3D

## Representacao 3D animada de Heroi, Mob, NPC ou Recurso no estilo Lineage 2 / Shaiya / Avatara.
##
## 100% PRONTO PARA MIXAMO:
## Se voce colocar um modelo .glb baixado do Mixamo em res://assets/models/
## (ex: hero_warrior.glb, hero_arcanist.glb, hero_blacksmith.glb, goblin_scout.glb),
## este script carrega automaticamente o esqueleto 3D e toca as animacoes reais (Idle/Run/Attack)!
## Caso contrario, usa um guerreiro articulado de proporcoes humanas (1.82m) com animacao de corrida e golpe.

var entity_id: String = ""
var entity_type: int = MmoNetClient.TYPE_PLAYER
var display_name: String = ""
var is_local_player: bool = false
var is_boss: bool = false
var is_boss_chest: bool = false

var current_hp: int = 200
var max_hp: int = 200
var has_vitals: bool = false

var target_position: Vector3 = Vector3.ZERO
var target_yaw: float = 0.0

var _model_root: Node3D
var _anim_player: AnimationPlayer = null
var _current_anim: String = ""
var _attack_timer: float = 0.0
var _walk_phase: float = 0.0
var _walk_blend: float = 0.0
var _idle_time: float = 0.0

# Partes articuladas do rig humanoide realista (fallback ate o usuario plugar Mixamo .glb)
var _torso_pivot: Node3D = null
var _left_leg: Node3D = null
var _right_leg: Node3D = null
var _left_arm: Node3D = null
var _right_arm: Node3D = null
var _cape_mesh: MeshInstance3D = null
var _weapon_node: Node3D = null

var _name_label: Label3D = null
var _hp_bar_bg: MeshInstance3D = null
var _hp_bar_fill: MeshInstance3D = null
var _target_ring: MeshInstance3D = null
var _class_label: String = "APRENDIZ"


func setup(p_id: String, p_type: int, p_name: String, p_local: bool, p_pos: Vector3, p_yaw: float) -> void:
	entity_id = p_id
	entity_type = p_type
	display_name = p_name
	is_local_player = p_local
	is_boss = (p_type == MmoNetClient.TYPE_MONSTER and p_name.to_lower().contains("rei"))
	is_boss_chest = (p_type == MmoNetClient.TYPE_RESOURCE_NODE and p_name.to_lower().contains("bau"))

	position = p_pos
	target_position = p_pos
	target_yaw = p_yaw

	_model_root = Node3D.new()
	_model_root.name = "ModelRoot"
	_model_root.rotation.y = p_yaw
	add_child(_model_root)

	_build_visual_mesh()
	_build_target_ring()
	_build_floating_nameplate_and_hp()


func set_class_appearance(class_name_str: String) -> void:
	if _class_label == class_name_str:
		return
	_class_label = class_name_str
	if entity_type == MmoNetClient.TYPE_PLAYER:
		_rebuild_model()
		spawn_vfx_burst(Color(1.0, 0.84, 0.24), 1.6)


func _rebuild_model() -> void:
	for ch in _model_root.get_children():
		ch.queue_free()
	_anim_player = null
	_torso_pivot = null
	_left_leg = null
	_right_leg = null
	_left_arm = null
	_right_arm = null
	_cape_mesh = null
	_weapon_node = null
	_build_visual_mesh()


func _build_visual_mesh() -> void:
	# 1. Tenta carregar modelo .glb real (Goblin esculpido, Bau Dourado ou personagem Mixamo do usuario!)
	var glb_path := _resolve_glb_path()
	if not glb_path.is_empty() and ResourceLoader.exists(glb_path):
		var packed: Resource = load(glb_path)
		if packed is PackedScene:
			var inst: Node3D = packed.instantiate()
			if is_boss:
				inst.scale = Vector3.ONE * 1.9
			elif is_boss_chest:
				inst.scale = Vector3.ONE * 1.25
			_model_root.add_child(inst)
			_anim_player = _find_animation_player(inst)
			if _anim_player != null:
				_play_best_anim(["idle", "Idle", "standing"])
			return

	# 2. Fallback por tipo de entidade
	if entity_type == MmoNetClient.TYPE_RESOURCE_NODE:
		_build_darksteel_vein_mesh()
	else:
		_build_realistic_humanoid_rig()


func _resolve_glb_path() -> String:
	if entity_type == MmoNetClient.TYPE_MONSTER:
		return "res://assets/models/goblin_scout.glb"
	if is_boss_chest:
		return "res://assets/models/boss_chest_gold.glb"
	if entity_type == MmoNetClient.TYPE_NPC:
		if ResourceLoader.exists("res://assets/models/npc_blacksmith.glb"):
			return "res://assets/models/npc_blacksmith.glb"
		return ""
	if entity_type == MmoNetClient.TYPE_PLAYER:
		var cls := _class_label.to_upper()
		if cls.contains("LENDARIO") and ResourceLoader.exists("res://assets/models/hero_legendary.glb"):
			return "res://assets/models/hero_legendary.glb"
		if cls.contains("ARCANISTA") and ResourceLoader.exists("res://assets/models/hero_arcanist.glb"):
			return "res://assets/models/hero_arcanist.glb"
		if cls.contains("FERREIRO") and ResourceLoader.exists("res://assets/models/hero_blacksmith.glb"):
			return "res://assets/models/hero_blacksmith.glb"
		if ResourceLoader.exists("res://assets/models/hero_warrior.glb"):
			return "res://assets/models/hero_warrior.glb"
	return ""


func _build_realistic_humanoid_rig() -> void:
	# Guerreiro / Paladino / Arcanista de proporcoes humanas reais (1.82m) estilo Lineage 2 / Shaiya
	var cls := _class_label.to_upper()
	var is_npc := (entity_type == MmoNetClient.TYPE_NPC)

	var armor_col := Color(0.24, 0.28, 0.36)
	var trim_col := Color(0.84, 0.68, 0.28)
	var cape_col := Color(0.58, 0.12, 0.14)
	if is_npc:
		armor_col = Color(0.32, 0.24, 0.18)
		cape_col = Color(0.42, 0.22, 0.12)
	elif cls.contains("LENDARIO"):
		armor_col = Color(0.86, 0.68, 0.22)
		trim_col = Color(1.0, 0.90, 0.45)
		cape_col = Color(0.72, 0.10, 0.14)
	elif cls.contains("ARCANISTA"):
		armor_col = Color(0.22, 0.16, 0.42)
		trim_col = Color(0.68, 0.52, 1.0)
		cape_col = Color(0.28, 0.16, 0.56)
	elif cls.contains("FERREIRO"):
		armor_col = Color(0.36, 0.26, 0.20)
		trim_col = Color(0.95, 0.55, 0.18)
		cape_col = Color(0.30, 0.18, 0.12)
	elif cls.contains("MINERADOR"):
		armor_col = Color(0.18, 0.30, 0.38)
		trim_col = Color(0.45, 0.78, 1.0)
		cape_col = Color(0.14, 0.26, 0.36)

	var armor_mat := StandardMaterial3D.new()
	armor_mat.albedo_color = armor_col
	armor_mat.metallic = 0.68
	armor_mat.roughness = 0.34

	var trim_mat := StandardMaterial3D.new()
	trim_mat.albedo_color = trim_col
	trim_mat.metallic = 0.85
	trim_mat.roughness = 0.24

	var skin_mat := StandardMaterial3D.new()
	skin_mat.albedo_color = Color(0.85, 0.68, 0.56)
	skin_mat.roughness = 0.72

	var hair_mat := StandardMaterial3D.new()
	hair_mat.albedo_color = Color(0.12, 0.09, 0.08)
	hair_mat.roughness = 0.85

	var cape_mat := StandardMaterial3D.new()
	cape_mat.albedo_color = cape_col
	cape_mat.roughness = 0.88

	# Pernas articuladas (pivot no quadril Y=0.88)
	_left_leg = _make_limb(Vector3(-0.14, 0.88, 0.0), Vector3(0.16, 0.86, 0.18), armor_mat)
	_right_leg = _make_limb(Vector3(0.14, 0.88, 0.0), Vector3(0.16, 0.86, 0.18), armor_mat)
	_model_root.add_child(_left_leg)
	_model_root.add_child(_right_leg)

	# Tronco + Peitoral de Aco + Ombreiras + Cabeca + Capa
	_torso_pivot = Node3D.new()
	_torso_pivot.position = Vector3(0.0, 0.90, 0.0)
	_model_root.add_child(_torso_pivot)

	_add_mesh_box(_torso_pivot, Vector3(0.0, 0.30, 0.0), Vector3(0.44, 0.56, 0.26), armor_mat)
	_add_mesh_box(_torso_pivot, Vector3(0.0, 0.06, 0.0), Vector3(0.46, 0.10, 0.28), trim_mat)
	# Ombreiras medievais esculpidas
	_add_mesh_sphere(_torso_pivot, Vector3(-0.30, 0.50, 0.0), 0.15, trim_mat)
	_add_mesh_sphere(_torso_pivot, Vector3(0.30, 0.50, 0.0), 0.15, trim_mat)

	# Cabeca de proporcao humana realista (0.24m) + cabelo escuro
	_add_mesh_sphere(_torso_pivot, Vector3(0.0, 0.74, 0.0), 0.135, skin_mat)
	_add_mesh_sphere(_torso_pivot, Vector3(0.0, 0.78, -0.02), 0.142, hair_mat)

	# Capa esvoacante nas costas (-Z)
	_cape_mesh = _add_mesh_box(_torso_pivot, Vector3(0.0, 0.05, -0.18), Vector3(0.46, 0.95, 0.05), cape_mat)
	_cape_mesh.rotation_degrees.x = 10.0

	# Bracos articulados (pivot nos ombros)
	_left_arm = _make_limb(Vector3(-0.30, 0.50, 0.0), Vector3(0.13, 0.62, 0.14), armor_mat)
	_right_arm = _make_limb(Vector3(0.30, 0.50, 0.0), Vector3(0.13, 0.62, 0.14), armor_mat)
	_torso_pivot.add_child(_left_arm)
	_torso_pivot.add_child(_right_arm)

	# Arma medieval brilhante na mao direita (muda conforme a classe!)
	_weapon_node = Node3D.new()
	_weapon_node.position = Vector3(0.0, -0.58, 0.12)
	_weapon_node.rotation_degrees.x = 72.0
	_right_arm.add_child(_weapon_node)

	var blade_mat := StandardMaterial3D.new()
	blade_mat.albedo_color = Color(0.84, 0.88, 0.96)
	blade_mat.metallic = 0.92
	blade_mat.roughness = 0.18
	if cls.contains("LENDARIO"):
		blade_mat.albedo_color = Color(1.0, 0.84, 0.30)
		blade_mat.emission_enabled = true
		blade_mat.emission = Color(1.0, 0.72, 0.18)
		blade_mat.emission_energy_multiplier = 1.6
	elif cls.contains("ARCANISTA"):
		blade_mat.albedo_color = Color(0.60, 0.42, 1.0)
		blade_mat.emission_enabled = true
		blade_mat.emission = Color(0.55, 0.38, 1.0)
		blade_mat.emission_energy_multiplier = 2.0

	if cls.contains("ARCANISTA"):
		_add_mesh_box(_weapon_node, Vector3(0.0, 0.45, 0.0), Vector3(0.06, 1.55, 0.06), trim_mat)
		_add_mesh_sphere(_weapon_node, Vector3(0.0, 1.28, 0.0), 0.16, blade_mat)
	else:
		# Montante medieval / Machado de batalha
		_add_mesh_box(_weapon_node, Vector3(0.0, -0.10, 0.0), Vector3(0.05, 0.30, 0.05), trim_mat)
		_add_mesh_box(_weapon_node, Vector3(0.0, 0.08, 0.0), Vector3(0.28, 0.06, 0.08), trim_mat)
		_add_mesh_box(_weapon_node, Vector3(0.0, 0.65, 0.0), Vector3(0.09, 1.08, 0.04), blade_mat)


func _build_darksteel_vein_mesh() -> void:
	var rock := StandardMaterial3D.new()
	rock.albedo_color = Color(0.18, 0.19, 0.24)
	rock.roughness = 0.92

	var crystal := StandardMaterial3D.new()
	crystal.albedo_color = Color(0.45, 0.38, 1.0)
	crystal.emission_enabled = true
	crystal.emission = Color(0.42, 0.36, 1.0)
	crystal.emission_energy_multiplier = 2.4
	crystal.metallic = 0.55
	crystal.roughness = 0.22

	_add_mesh_sphere(_model_root, Vector3(0.0, 0.42, 0.0), 0.72, rock)
	for offset in [Vector3(-0.25, 0.85, 0.15), Vector3(0.22, 0.95, -0.10), Vector3(0.0, 1.12, 0.0)]:
		var cm := CylinderMesh.new()
		cm.top_radius = 0.02
		cm.bottom_radius = 0.20
		cm.height = 0.95
		cm.radial_segments = 5
		var ci := MeshInstance3D.new()
		ci.mesh = cm
		ci.position = offset
		ci.rotation_degrees = Vector3(offset.z * 50.0, 0.0, -offset.x * 50.0)
		ci.material_override = crystal
		_model_root.add_child(ci)

	var light := OmniLight3D.new()
	light.position = Vector3(0.0, 1.0, 0.0)
	light.light_color = Color(0.50, 0.45, 1.0)
	light.light_energy = 1.25
	light.omni_range = 4.8
	_model_root.add_child(light)


func _build_target_ring() -> void:
	var torus := TorusMesh.new()
	torus.inner_radius = 0.78 if not is_boss else 1.45
	torus.outer_radius = 0.94 if not is_boss else 1.72
	torus.rings = 24
	torus.ring_segments = 6

	var mat := StandardMaterial3D.new()
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	var ring_col := Color(0.98, 0.24, 0.22) if entity_type == MmoNetClient.TYPE_MONSTER else Color(0.98, 0.84, 0.28)
	mat.albedo_color = ring_col
	mat.emission_enabled = true
	mat.emission = ring_col
	mat.emission_energy_multiplier = 2.0

	_target_ring = MeshInstance3D.new()
	_target_ring.mesh = torus
	_target_ring.position = Vector3(0.0, 0.06, 0.0)
	_target_ring.material_override = mat
	_target_ring.visible = false
	add_child(_target_ring)


func _build_floating_nameplate_and_hp() -> void:
	var y_h := 2.25
	if is_boss:
		y_h = 3.35
	elif entity_type == MmoNetClient.TYPE_MONSTER:
		y_h = 1.95
	elif entity_type == MmoNetClient.TYPE_RESOURCE_NODE:
		y_h = 1.65

	_name_label = Label3D.new()
	_name_label.position = Vector3(0.0, y_h, 0.0)
	_name_label.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	_name_label.font_size = 38 if is_boss else 30
	_name_label.outline_size = 8
	_name_label.outline_modulate = Color(0.03, 0.03, 0.05, 0.92)
	_name_label.pixel_size = 0.0065

	if is_boss:
		_name_label.text = "<WORLD BOSS> " + display_name.to_upper()
		_name_label.modulate = Color(1.0, 0.84, 0.28)
	elif is_boss_chest:
		_name_label.text = "[BAU LENDARIO] " + display_name
		_name_label.modulate = Color(1.0, 0.92, 0.35)
	elif entity_type == MmoNetClient.TYPE_NPC:
		_name_label.text = "[MESTRE] " + display_name
		_name_label.modulate = Color(1.0, 0.88, 0.45)
	elif entity_type == MmoNetClient.TYPE_RESOURCE_NODE:
		_name_label.text = display_name
		_name_label.modulate = Color(0.68, 0.78, 1.0)
	elif entity_type == MmoNetClient.TYPE_MONSTER:
		_name_label.text = display_name
		_name_label.modulate = Color(1.0, 0.56, 0.50)
	else:
		_name_label.text = display_name
		_name_label.modulate = Color(0.64, 0.96, 1.0)
	add_child(_name_label)

	if entity_type == MmoNetClient.TYPE_MONSTER or entity_type == MmoNetClient.TYPE_PLAYER:
		var bar_w := 1.65 if is_boss else 1.05
		var bg_m := QuadMesh.new()
		bg_m.size = Vector2(bar_w, 0.13)
		var bg_mat := StandardMaterial3D.new()
		bg_mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		bg_mat.billboard_mode = BaseMaterial3D.BILLBOARD_ENABLED
		bg_mat.albedo_color = Color(0.08, 0.06, 0.08, 0.85)
		_hp_bar_bg = MeshInstance3D.new()
		_hp_bar_bg.mesh = bg_m
		_hp_bar_bg.position = Vector3(0.0, y_h - 0.26, 0.0)
		_hp_bar_bg.material_override = bg_mat
		_hp_bar_bg.visible = false
		add_child(_hp_bar_bg)

		var fg_m := QuadMesh.new()
		fg_m.size = Vector2(bar_w - 0.04, 0.09)
		var fg_mat := StandardMaterial3D.new()
		fg_mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		fg_mat.billboard_mode = BaseMaterial3D.BILLBOARD_ENABLED
		fg_mat.albedo_color = Color(0.92, 0.18, 0.18) if entity_type == MmoNetClient.TYPE_MONSTER else Color(0.20, 0.82, 0.36)
		_hp_bar_fill = MeshInstance3D.new()
		_hp_bar_fill.mesh = fg_m
		_hp_bar_fill.position = Vector3(0.0, y_h - 0.26, 0.01)
		_hp_bar_fill.material_override = fg_mat
		_hp_bar_fill.visible = false
		add_child(_hp_bar_fill)


func set_selected(selected: bool) -> void:
	if _target_ring != null:
		_target_ring.visible = selected


func update_vitals(cur: int, mx: int) -> void:
	current_hp = cur
	max_hp = maxi(1, mx)
	has_vitals = true
	if _hp_bar_bg != null and _hp_bar_fill != null:
		var show := not is_local_player
		_hp_bar_bg.visible = show
		_hp_bar_fill.visible = show
		var ratio := clampf(float(current_hp) / float(max_hp), 0.0, 1.0)
		_hp_bar_fill.scale.x = maxf(0.001, ratio)


func apply_server_position(pos: Vector3, yaw: float) -> void:
	target_position = pos
	target_yaw = yaw


func trigger_attack_animation() -> void:
	_attack_timer = 0.42
	if _anim_player != null:
		_play_best_anim(["attack", "slash", "Attack", "Slash", "punch"])


func spawn_vfx_burst(col: Color, scale_mult: float = 1.0) -> void:
	var burst := GPUParticles3D.new()
	burst.position = Vector3(0.0, 1.0, 0.0)
	burst.one_shot = true
	burst.explosiveness = 0.92
	burst.amount = 28
	burst.lifetime = 0.55

	var pm := ParticleProcessMaterial.new()
	pm.direction = Vector3(0.0, 1.0, 0.0)
	pm.spread = 180.0
	pm.initial_velocity_min = 2.0 * scale_mult
	pm.initial_velocity_max = 4.6 * scale_mult
	pm.gravity = Vector3(0.0, -3.5, 0.0)
	pm.scale_min = 0.12 * scale_mult
	pm.scale_max = 0.28 * scale_mult
	pm.color = col
	burst.process_material = pm

	var sphere := SphereMesh.new()
	sphere.radius = 0.12
	sphere.height = 0.24
	var mat := StandardMaterial3D.new()
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	mat.albedo_color = col
	mat.emission_enabled = true
	mat.emission = col
	mat.emission_energy_multiplier = 3.0
	sphere.material = mat
	burst.draw_pass_1 = sphere
	burst.emitting = true
	add_child(burst)

	# Auto-limpeza apos terminar a explosao
	get_tree().create_timer(0.8).timeout.connect(func():
		if is_instance_valid(burst):
			burst.queue_free()
	)


func spawn_floating_damage(text: String, col: Color) -> void:
	var lbl := Label3D.new()
	lbl.text = text
	lbl.modulate = col
	lbl.font_size = 52
	lbl.outline_size = 12
	lbl.outline_modulate = Color(0.02, 0.02, 0.04, 0.95)
	lbl.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	lbl.pixel_size = 0.0075
	lbl.position = Vector3(randf_range(-0.35, 0.35), 2.1 if not is_boss else 3.1, randf_range(-0.2, 0.2))
	add_child(lbl)

	var tw := create_tween()
	tw.set_parallel(true)
	tw.tween_property(lbl, "position:y", lbl.position.y + 1.25, 0.95).set_ease(Tween.EASE_OUT)
	tw.tween_property(lbl, "modulate:a", 0.0, 0.95).set_delay(0.25)
	tw.chain().tween_callback(lbl.queue_free)


func _process(delta: float) -> void:
	_idle_time += delta
	var prev_pos := position
	position = position.lerp(target_position, clampf(delta * 14.0, 0.0, 1.0))

	var move_dist := Vector2(position.x - prev_pos.x, position.z - prev_pos.z).length()
	var moving := move_dist > (delta * 0.45)

	if moving:
		_walk_blend = lerpf(_walk_blend, 1.0, clampf(delta * 12.0, 0.0, 1.0))
		_walk_phase += delta * 11.5
		if _attack_timer <= 0.0 and _anim_player != null:
			_play_best_anim(["run", "Run", "walk", "Walk"])
	else:
		_walk_blend = lerpf(_walk_blend, 0.0, clampf(delta * 10.0, 0.0, 1.0))
		if _attack_timer <= 0.0 and _anim_player != null:
			_play_best_anim(["idle", "Idle", "standing"])

	_model_root.rotation.y = lerp_angle(_model_root.rotation.y, target_yaw, clampf(delta * 14.0, 0.0, 1.0))

	if _attack_timer > 0.0:
		_attack_timer = maxf(0.0, _attack_timer - delta)

	# Animacao articulada suave do guerreiro humanoide (corrida + respiracao + golpe de espada)
	if _left_leg != null and _right_leg != null:
		var leg_swing := sin(_walk_phase) * 0.62 * _walk_blend
		_left_leg.rotation.x = leg_swing
		_right_leg.rotation.x = -leg_swing
		_left_arm.rotation.x = -leg_swing * 0.75
		if _attack_timer > 0.0:
			var p := 1.0 - (_attack_timer / 0.42)
			_right_arm.rotation.x = -1.65 * sin(p * PI)
			_torso_pivot.rotation.y = 0.45 * sin(p * PI)
		else:
			_right_arm.rotation.x = leg_swing * 0.65 - 0.18
			_torso_pivot.rotation.y = 0.0
		_torso_pivot.position.y = 0.90 + absf(sin(_walk_phase)) * 0.06 * _walk_blend + sin(_idle_time * 2.2) * 0.015
		if _cape_mesh != null:
			_cape_mesh.rotation_degrees.x = 10.0 + _walk_blend * 26.0 + sin(_idle_time * 3.0) * 3.5

	if _target_ring != null and _target_ring.visible:
		_target_ring.rotation.y += delta * 1.8

	if is_boss_chest:
		_model_root.position.y = 0.08 + sin(_idle_time * 3.0) * 0.06


static func _make_limb(pivot_pos: Vector3, size: Vector3, mat: Material) -> Node3D:
	var pivot := Node3D.new()
	pivot.position = pivot_pos
	var mi := MeshInstance3D.new()
	var bm := BoxMesh.new()
	bm.size = size
	mi.mesh = bm
	mi.position = Vector3(0.0, -size.y * 0.5, 0.0)
	mi.material_override = mat
	pivot.add_child(mi)
	return pivot


static func _add_mesh_box(parent: Node3D, pos: Vector3, size: Vector3, mat: Material) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	var bm := BoxMesh.new()
	bm.size = size
	mi.mesh = bm
	mi.position = pos
	mi.material_override = mat
	parent.add_child(mi)
	return mi


static func _add_mesh_sphere(parent: Node3D, pos: Vector3, radius: float, mat: Material) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	var sm := SphereMesh.new()
	sm.radius = radius
	sm.height = radius * 2.0
	mi.mesh = sm
	mi.position = pos
	mi.material_override = mat
	parent.add_child(mi)
	return mi


static func _find_animation_player(node: Node) -> AnimationPlayer:
	if node is AnimationPlayer:
		return node
	for child in node.get_children():
		var found := _find_animation_player(child)
		if found != null:
			return found
	return null


func _play_best_anim(keywords: Array[String]) -> void:
	if _anim_player == null:
		return
	var anims := _anim_player.get_animation_list()
	for kw in keywords:
		for a in anims:
			if a.to_lower().contains(kw.to_lower()):
				if _current_anim != a:
					_current_anim = a
					_anim_player.play(a, 0.18)
				return
