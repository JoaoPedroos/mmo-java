class_name EntityVisual
extends Node3D

## Representacao 3D estilo AVATARA / LINEAGE 2 com armadura esculpida, animacoes reais
## de locomocao/combate/6 skills e efeitos visuais 3D (VFX) dedicados por habilidade!
##
## 100% PRONTO PARA MIXAMO:
## Se voce colocar um .glb do Mixamo em res://assets/models/ (hero_warrior.glb, etc.),
## este script carrega automaticamente o esqueleto + AnimationPlayer e ainda dispara os VFX 3D!

signal camera_shake_requested(intensity: float, duration: float)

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
var _walk_phase: float = 0.0
var _walk_blend: float = 0.0
var _idle_time: float = 0.0

# Estado de animacao de skill/ataque (0=nenhuma, 1=slash, 2=whirlwind, 3=slam, 4=shadow, 5=arcane, 6=mythic)
var _active_skill_anim: int = 0
var _skill_timer: float = 0.0
var _skill_duration: float = 0.0
var _hit_flash_timer: float = 0.0

# Rig humanoide esculpido estilo Avatara (1.84m)
var _hip_root: Node3D = null
var _torso_pivot: Node3D = null
var _head_pivot: Node3D = null
var _left_leg: Node3D = null
var _right_leg: Node3D = null
var _left_arm: Node3D = null
var _right_arm: Node3D = null
var _cape_pivot: Node3D = null
var _weapon_node: Node3D = null
var _boss_aura_ring: MeshInstance3D = null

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
		spawn_vfx_burst(Color(1.0, 0.84, 0.24), 1.8)


func _rebuild_model() -> void:
	for ch in _model_root.get_children():
		ch.queue_free()
	_anim_player = null
	_hip_root = null
	_torso_pivot = null
	_head_pivot = null
	_left_leg = null
	_right_leg = null
	_left_arm = null
	_right_arm = null
	_cape_pivot = null
	_weapon_node = null
	_boss_aura_ring = null
	_build_visual_mesh()


func _build_visual_mesh() -> void:
	var glb_path: String = _resolve_glb_path()
	if not glb_path.is_empty() and ResourceLoader.exists(glb_path):
		var packed: Resource = load(glb_path)
		if packed is PackedScene:
			var inst: Node3D = packed.instantiate()
			if is_boss:
				inst.scale = Vector3.ONE * 1.95
			elif is_boss_chest:
				inst.scale = Vector3.ONE * 1.25
			_model_root.add_child(inst)
			if is_boss:
				_decorate_boss_monster()
			_anim_player = _find_animation_player(inst)
			if _anim_player != null:
				_play_best_anim(["idle", "Idle", "standing"])
			return

	if entity_type == MmoNetClient.TYPE_RESOURCE_NODE:
		_build_darksteel_vein_mesh()
	else:
		_build_avatara_hero_rig()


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


func _decorate_boss_monster() -> void:
	# Coroa dourada de guerra + aura flamejante vermelha sob os pes do Rei Goblin!
	var gold_mat := _make_metal_mat(Color(1.0, 0.80, 0.22), 0.92, 0.18, Color(0.8, 0.55, 0.10), 0.45)
	var crown := Node3D.new()
	crown.position = Vector3(0.0, 3.05, 0.05)
	_model_root.add_child(crown)

	var band_m := TorusMesh.new()
	band_m.inner_radius = 0.26
	band_m.outer_radius = 0.34
	var band := MeshInstance3D.new()
	band.mesh = band_m
	band.material_override = gold_mat
	crown.add_child(band)

	for i in range(5):
		var a: float = (TAU / 5.0) * float(i)
		var spike_m := CylinderMesh.new()
		spike_m.top_radius = 0.01
		spike_m.bottom_radius = 0.07
		spike_m.height = 0.32
		var sp := MeshInstance3D.new()
		sp.mesh = spike_m
		sp.position = Vector3(cos(a) * 0.29, 0.16, sin(a) * 0.29)
		sp.material_override = gold_mat
		crown.add_child(sp)

	# Aura rubra pulsante no chao do World Boss
	var aura_m := TorusMesh.new()
	aura_m.inner_radius = 1.45
	aura_m.outer_radius = 1.68
	_boss_aura_ring = MeshInstance3D.new()
	_boss_aura_ring.mesh = aura_m
	_boss_aura_ring.position = Vector3(0.0, 0.06, 0.0)
	var aura_mat := StandardMaterial3D.new()
	aura_mat.albedo_color = Color(1.0, 0.18, 0.12, 0.75)
	aura_mat.emission_enabled = true
	aura_mat.emission = Color(1.0, 0.20, 0.08)
	aura_mat.emission_energy_multiplier = 2.6
	aura_mat.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	aura_mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	_boss_aura_ring.material_override = aura_mat
	_model_root.add_child(_boss_aura_ring)


func _build_avatara_hero_rig() -> void:
	# Armadura medieval esculpida estilo AVATARA / LINEAGE 2 (silhueta heroica, ombreiras,
	# elmo com visor luminoso, capa animada e espada runica / cajado arcano / martelo de forja)
	var cls := _class_label.to_upper()
	var is_npc := (entity_type == MmoNetClient.TYPE_NPC)

	var armor_col := Color(0.16, 0.19, 0.26)
	var trim_col := Color(0.88, 0.70, 0.26)
	var cape_col := Color(0.56, 0.10, 0.14)
	var glow_col := Color(0.32, 0.78, 1.0)
	if is_npc:
		armor_col = Color(0.28, 0.20, 0.14)
		trim_col = Color(0.76, 0.56, 0.24)
		cape_col = Color(0.38, 0.18, 0.10)
		glow_col = Color(1.0, 0.56, 0.18)
	elif cls.contains("LENDARIO"):
		armor_col = Color(0.86, 0.68, 0.22)
		trim_col = Color(1.0, 0.94, 0.58)
		cape_col = Color(0.72, 0.08, 0.12)
		glow_col = Color(1.0, 0.82, 0.28)
	elif cls.contains("ARCANISTA"):
		armor_col = Color(0.16, 0.12, 0.34)
		trim_col = Color(0.72, 0.56, 1.0)
		cape_col = Color(0.26, 0.12, 0.52)
		glow_col = Color(0.76, 0.44, 1.0)
	elif cls.contains("FERREIRO"):
		armor_col = Color(0.30, 0.22, 0.18)
		trim_col = Color(0.95, 0.56, 0.18)
		cape_col = Color(0.28, 0.14, 0.10)
		glow_col = Color(1.0, 0.48, 0.14)
	elif cls.contains("MINERADOR"):
		armor_col = Color(0.14, 0.26, 0.34)
		trim_col = Color(0.46, 0.80, 1.0)
		cape_col = Color(0.12, 0.22, 0.32)
		glow_col = Color(0.36, 0.88, 1.0)

	var armor_mat := _make_metal_mat(armor_col, 0.76, 0.28, Color.BLACK, 0.0)
	var dark_steel := _make_metal_mat(armor_col.darkened(0.35), 0.72, 0.36, Color.BLACK, 0.0)
	var trim_mat := _make_metal_mat(trim_col, 0.90, 0.20, trim_col * 0.25, 0.25)
	var rune_mat := _make_metal_mat(glow_col, 0.2, 0.15, glow_col, 2.8)
	var cape_mat := StandardMaterial3D.new()
	cape_mat.albedo_color = cape_col
	cape_mat.roughness = 0.85
	cape_mat.cull_mode = BaseMaterial3D.CULL_DISABLED

	_hip_root = Node3D.new()
	_hip_root.position = Vector3.ZERO
	_model_root.add_child(_hip_root)

	# Pernas articuladas com coxas blindadas + joelheiras douradas + botas pontudas
	_left_leg = _build_armored_leg(Vector3(-0.15, 0.88, 0.0), armor_mat, dark_steel, trim_mat)
	_right_leg = _build_armored_leg(Vector3(0.15, 0.88, 0.0), armor_mat, dark_steel, trim_mat)
	_hip_root.add_child(_left_leg)
	_hip_root.add_child(_right_leg)

	# Tronco heroico V-taper + peitoral esculpido + gema runica no peito
	_torso_pivot = Node3D.new()
	_torso_pivot.position = Vector3(0.0, 0.90, 0.0)
	_hip_root.add_child(_torso_pivot)

	# Cintura + fivela dourada + placas laterais (tassets)
	_add_capsule(_torso_pivot, Vector3(0.0, 0.12, 0.0), 0.17, 0.28, dark_steel)
	_add_box_part(_torso_pivot, Vector3(0.0, 0.08, 0.0), Vector3(0.42, 0.10, 0.28), trim_mat)
	_add_box_part(_torso_pivot, Vector3(-0.22, -0.04, 0.02), Vector3(0.12, 0.24, 0.22), armor_mat)
	_add_box_part(_torso_pivot, Vector3(0.22, -0.04, 0.02), Vector3(0.12, 0.24, 0.22), armor_mat)

	# Peitoral largo (V-taper) + rebordo dourado + cristal runico brilhante
	var chest_m := CylinderMesh.new()
	chest_m.top_radius = 0.27
	chest_m.bottom_radius = 0.18
	chest_m.height = 0.46
	chest_m.radial_segments = 10
	var chest := MeshInstance3D.new()
	chest.mesh = chest_m
	chest.position = Vector3(0.0, 0.36, 0.0)
	chest.scale = Vector3(1.08, 1.0, 0.76)
	chest.material_override = armor_mat
	_torso_pivot.add_child(chest)

	# Placa peitoral frontal em relevo + gema brilhante
	_add_box_part(_torso_pivot, Vector3(0.0, 0.42, 0.17), Vector3(0.32, 0.24, 0.08), trim_mat)
	var gem_m := SphereMesh.new()
	gem_m.radius = 0.055
	var gem := MeshInstance3D.new()
	gem.mesh = gem_m
	gem.position = Vector3(0.0, 0.42, 0.22)
	gem.material_override = rune_mat
	_torso_pivot.add_child(gem)

	# Ombreiras largas esculpidas em camadas (icone de Lineage 2 / Avatara!)
	for side: float in [-1.0, 1.0]:
		var pauldron := Node3D.new()
		pauldron.position = Vector3(side * 0.34, 0.56, 0.0)
		pauldron.rotation.z = -side * 0.28
		_torso_pivot.add_child(pauldron)
		var p_mesh := SphereMesh.new()
		p_mesh.radius = 0.16
		p_mesh.height = 0.22
		var p_inst := MeshInstance3D.new()
		p_inst.mesh = p_mesh
		p_inst.scale = Vector3(1.25, 0.85, 1.05)
		p_inst.material_override = armor_mat
		pauldron.add_child(p_inst)
		var rim_m := TorusMesh.new()
		rim_m.inner_radius = 0.12
		rim_m.outer_radius = 0.16
		var rim := MeshInstance3D.new()
		rim.mesh = rim_m
		rim.position = Vector3(0.0, -0.04, 0.0)
		rim.material_override = trim_mat
		pauldron.add_child(rim)
		# Espinho/asa nas ombreiras
		var sp_m := CylinderMesh.new()
		sp_m.top_radius = 0.008
		sp_m.bottom_radius = 0.045
		sp_m.height = 0.22
		var sp := MeshInstance3D.new()
		sp.mesh = sp_m
		sp.position = Vector3(side * 0.10, 0.12, 0.0)
		sp.rotation.z = -side * 0.55
		sp.material_override = trim_mat
		pauldron.add_child(sp)

	# Cabeca + Elmo Medieval com Visor Luminoso + Crista / Asas
	_head_pivot = Node3D.new()
	_head_pivot.position = Vector3(0.0, 0.66, 0.0)
	_torso_pivot.add_child(_head_pivot)

	var helm_m := SphereMesh.new()
	helm_m.radius = 0.155
	helm_m.height = 0.32
	var helm := MeshInstance3D.new()
	helm.mesh = helm_m
	helm.position = Vector3(0.0, 0.12, 0.0)
	helm.material_override = armor_mat
	_head_pivot.add_child(helm)

	# Visor luminoso estilo Cavaleiro das Trevas / Avatara
	_add_box_part(_head_pivot, Vector3(0.0, 0.12, 0.135), Vector3(0.18, 0.045, 0.05), rune_mat)
	# Crista dourada no topo do elmo
	_add_box_part(_head_pivot, Vector3(0.0, 0.28, -0.02), Vector3(0.04, 0.10, 0.26), trim_mat)
	# Pluma/asas laterais do elmo
	for side: float in [-1.0, 1.0]:
		var wing_m := PrismMesh.new()
		wing_m.size = Vector3(0.04, 0.18, 0.14)
		var wing := MeshInstance3D.new()
		wing.mesh = wing_m
		wing.position = Vector3(side * 0.15, 0.20, -0.02)
		wing.rotation = Vector3(-0.35, 0.0, -side * 0.45)
		wing.material_override = trim_mat
		_head_pivot.add_child(wing)

	# Capa heroica articulada (balanca no vento e na corrida!)
	_cape_pivot = Node3D.new()
	_cape_pivot.position = Vector3(0.0, 0.58, -0.18)
	_torso_pivot.add_child(_cape_pivot)
	var cape_m := BoxMesh.new()
	cape_m.size = Vector3(0.56, 1.08, 0.03)
	var cape_inst := MeshInstance3D.new()
	cape_inst.mesh = cape_m
	cape_inst.position = Vector3(0.0, -0.54, -0.04)
	cape_inst.rotation.x = 0.10
	cape_inst.material_override = cape_mat
	_cape_pivot.add_child(cape_inst)
	# Barra dourada na bainha da capa
	_add_box_part(_cape_pivot, Vector3(0.0, -1.06, -0.09), Vector3(0.56, 0.05, 0.035), trim_mat)

	# Bracos articulados com manoplas blindadas
	_left_arm = _build_armored_arm(Vector3(-0.36, 0.52, 0.0), armor_mat, dark_steel, trim_mat)
	_right_arm = _build_armored_arm(Vector3(0.36, 0.52, 0.0), armor_mat, dark_steel, trim_mat)
	_torso_pivot.add_child(_left_arm)
	_torso_pivot.add_child(_right_arm)

	# Arma heroica detalhada na mao direita
	_weapon_node = Node3D.new()
	_weapon_node.position = Vector3(0.0, -0.56, 0.10)
	_right_arm.add_child(_weapon_node)

	if cls.contains("ARCANISTA"):
		# Cajado Arcano com orbe flutuante e aneis runicos
		_add_capsule(_weapon_node, Vector3(0.0, 0.32, 0.0), 0.028, 1.75, trim_mat)
		var orb_m := SphereMesh.new()
		orb_m.radius = 0.13
		var orb := MeshInstance3D.new()
		orb.mesh = orb_m
		orb.position = Vector3(0.0, 1.28, 0.0)
		orb.material_override = rune_mat
		_weapon_node.add_child(orb)
		var halo_m := TorusMesh.new()
		halo_m.inner_radius = 0.18
		halo_m.outer_radius = 0.21
		var halo := MeshInstance3D.new()
		halo.mesh = halo_m
		halo.position = Vector3(0.0, 1.28, 0.0)
		halo.rotation.x = PI * 0.35
		halo.material_override = trim_mat
		_weapon_node.add_child(halo)
	elif cls.contains("FERREIRO") or is_npc:
		# Martelo de Guerra Runico
		_add_capsule(_weapon_node, Vector3(0.0, 0.25, 0.0), 0.032, 1.15, dark_steel)
		_add_box_part(_weapon_node, Vector3(0.0, 0.82, 0.0), Vector3(0.24, 0.24, 0.46), armor_mat)
		_add_box_part(_weapon_node, Vector3(0.0, 0.82, 0.0), Vector3(0.26, 0.06, 0.48), rune_mat)
	else:
		# Montante / Greatsword Runica estilo Lineage 2 / Avatara
		var blade_mat := _make_metal_mat(Color(0.84, 0.88, 0.96), 0.95, 0.12, glow_col * 0.25, 0.35)
		_add_capsule(_weapon_node, Vector3(0.0, -0.08, 0.0), 0.025, 0.32, dark_steel)
		_add_box_part(_weapon_node, Vector3(0.0, 0.08, 0.0), Vector3(0.36, 0.06, 0.08), trim_mat)
		# Lamina larga com nucleo runico brilhante
		_add_box_part(_weapon_node, Vector3(0.0, 0.72, 0.0), Vector3(0.11, 1.18, 0.028), blade_mat)
		_add_box_part(_weapon_node, Vector3(0.0, 0.68, 0.0), Vector3(0.026, 0.96, 0.034), rune_mat)
		# Ponta da espada
		var tip_m := PrismMesh.new()
		tip_m.size = Vector3(0.11, 0.24, 0.028)
		var tip := MeshInstance3D.new()
		tip.mesh = tip_m
		tip.position = Vector3(0.0, 1.43, 0.0)
		tip.material_override = blade_mat
		_weapon_node.add_child(tip)
	_weapon_node.rotation.x = 1.25


func _build_armored_leg(pivot_pos: Vector3, armor_mat: Material, dark_mat: Material, trim_mat: Material) -> Node3D:
	var leg := Node3D.new()
	leg.position = pivot_pos
	_add_capsule(leg, Vector3(0.0, -0.22, 0.0), 0.095, 0.44, dark_mat)
	_add_capsule(leg, Vector3(0.0, -0.60, 0.0), 0.085, 0.44, armor_mat)
	# Joelheira dourada
	_add_box_part(leg, Vector3(0.0, -0.40, 0.08), Vector3(0.12, 0.12, 0.08), trim_mat)
	# Bota blindada
	_add_box_part(leg, Vector3(0.0, -0.82, 0.05), Vector3(0.14, 0.11, 0.24), armor_mat)
	return leg


func _build_armored_arm(pivot_pos: Vector3, armor_mat: Material, dark_mat: Material, trim_mat: Material) -> Node3D:
	var arm := Node3D.new()
	arm.position = pivot_pos
	_add_capsule(arm, Vector3(0.0, -0.18, 0.0), 0.072, 0.34, dark_mat)
	_add_capsule(arm, Vector3(0.0, -0.44, 0.0), 0.076, 0.32, armor_mat)
	_add_box_part(arm, Vector3(0.0, -0.54, 0.0), Vector3(0.12, 0.10, 0.12), trim_mat)
	return arm


func _add_capsule(parent: Node3D, pos: Vector3, r: float, h: float, mat: Material) -> void:
	var cm := CapsuleMesh.new()
	cm.radius = r
	cm.height = h
	var mi := MeshInstance3D.new()
	mi.mesh = cm
	mi.position = pos
	mi.material_override = mat
	parent.add_child(mi)


func _add_box_part(parent: Node3D, pos: Vector3, sz: Vector3, mat: Material) -> void:
	var bm := BoxMesh.new()
	bm.size = sz
	var mi := MeshInstance3D.new()
	mi.mesh = bm
	mi.position = pos
	mi.material_override = mat
	parent.add_child(mi)


func _make_metal_mat(col: Color, metal: float, rough: float, em_col: Color, em_pow: float) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = col
	m.metallic = metal
	m.roughness = rough
	if em_pow > 0.0:
		m.emission_enabled = true
		m.emission = em_col
		m.emission_energy_multiplier = em_pow
	return m


func _build_darksteel_vein_mesh() -> void:
	var rock_mat := _make_metal_mat(Color(0.18, 0.20, 0.26), 0.2, 0.88, Color.BLACK, 0.0)
	var crystal_mat := _make_metal_mat(Color(0.24, 0.74, 1.0), 0.25, 0.14, Color(0.22, 0.72, 1.0), 2.8)

	var base_m := CylinderMesh.new()
	base_m.top_radius = 0.65
	base_m.bottom_radius = 1.08
	base_m.height = 0.95
	base_m.radial_segments = 7
	var base := MeshInstance3D.new()
	base.mesh = base_m
	base.position = Vector3(0.0, 0.45, 0.0)
	base.material_override = rock_mat
	_model_root.add_child(base)

	for offset: Vector3 in [Vector3(-0.25, 0.88, 0.15), Vector3(0.22, 0.98, -0.10), Vector3(0.0, 1.16, 0.0)]:
		var pm := PrismMesh.new()
		pm.size = Vector3(0.32, 0.98, 0.32)
		var c := MeshInstance3D.new()
		c.mesh = pm
		c.position = offset
		c.rotation = Vector3(offset.z * 0.7, offset.x * 2.0, -offset.x * 0.7)
		c.material_override = crystal_mat
		_model_root.add_child(c)


func _build_target_ring() -> void:
	var torus := TorusMesh.new()
	torus.inner_radius = 0.92 if not is_boss else 1.55
	torus.outer_radius = 0.98 if is_local_player else (1.02 if not is_boss else 1.75)
	_target_ring = MeshInstance3D.new()
	_target_ring.mesh = torus
	_target_ring.position = Vector3(0.0, 0.06, 0.0)
	var mat := StandardMaterial3D.new()
	var ring_col: Color = Color(0.95, 0.92, 0.78, 0.72) if is_local_player else (Color(0.98, 0.24, 0.22) if entity_type == MmoNetClient.TYPE_MONSTER else Color(0.98, 0.84, 0.28))
	mat.albedo_color = ring_col
	mat.emission_enabled = true
	mat.emission = ring_col
	mat.emission_energy_multiplier = 1.6 if is_local_player else 2.4
	mat.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	_target_ring.material_override = mat
	_target_ring.visible = is_local_player
	add_child(_target_ring)


func _build_floating_nameplate_and_hp() -> void:
	var h: float = 2.38
	if is_boss:
		h = 3.75
	elif entity_type == MmoNetClient.TYPE_MONSTER:
		h = 2.05
	elif entity_type == MmoNetClient.TYPE_RESOURCE_NODE:
		h = 1.95

	_name_label = Label3D.new()
	_name_label.text = ("[BOSS] " + display_name) if is_boss else display_name
	_name_label.position = Vector3(0.0, h + 0.24, 0.0)
	_name_label.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	_name_label.no_depth_test = true
	_name_label.font_size = 34 if is_boss else 26
	_name_label.outline_size = 8
	_name_label.outline_modulate = Color(0.03, 0.03, 0.05, 0.96)
	if is_local_player:
		_name_label.modulate = Color(0.45, 0.98, 0.65)
	elif is_boss:
		_name_label.modulate = Color(1.0, 0.45, 0.25)
	elif entity_type == MmoNetClient.TYPE_MONSTER:
		_name_label.modulate = Color(1.0, 0.65, 0.62)
	elif entity_type == MmoNetClient.TYPE_NPC:
		_name_label.modulate = Color(1.0, 0.86, 0.42)
	elif is_boss_chest:
		_name_label.modulate = Color(1.0, 0.90, 0.35)
	else:
		_name_label.modulate = Color(0.46, 0.88, 1.0)
	add_child(_name_label)

	if entity_type == MmoNetClient.TYPE_MONSTER or entity_type == MmoNetClient.TYPE_PLAYER:
		var bar_w: float = 1.75 if is_boss else 1.05
		var bg_q := QuadMesh.new()
		bg_q.size = Vector2(bar_w, 0.11)
		_hp_bar_bg = MeshInstance3D.new()
		_hp_bar_bg.mesh = bg_q
		_hp_bar_bg.position = Vector3(0.0, h, 0.0)
		var bg_m := StandardMaterial3D.new()
		bg_m.albedo_color = Color(0.06, 0.07, 0.10, 0.88)
		bg_m.billboard_mode = BaseMaterial3D.BILLBOARD_ENABLED
		bg_m.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		bg_m.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
		bg_m.no_depth_test = true
		_hp_bar_bg.material_override = bg_m
		add_child(_hp_bar_bg)

		var fg_q := QuadMesh.new()
		fg_q.size = Vector2(bar_w - 0.04, 0.07)
		_hp_bar_fill = MeshInstance3D.new()
		_hp_bar_fill.mesh = fg_q
		_hp_bar_fill.position = Vector3(0.0, h, 0.01)
		var fg_m := StandardMaterial3D.new()
		fg_m.albedo_color = Color(0.22, 0.88, 0.44) if entity_type == MmoNetClient.TYPE_PLAYER else Color(0.92, 0.18, 0.18)
		fg_m.billboard_mode = BaseMaterial3D.BILLBOARD_ENABLED
		fg_m.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		fg_m.no_depth_test = true
		_hp_bar_fill.material_override = fg_m
		add_child(_hp_bar_fill)
		_hp_bar_bg.visible = not is_local_player
		_hp_bar_fill.visible = not is_local_player


func set_targeted(selected: bool) -> void:
	if _target_ring != null:
		_target_ring.visible = selected


func apply_server_position(pos: Vector3, yaw: float) -> void:
	target_position = pos
	target_yaw = yaw


func update_vitals(cur: int, mx: int) -> void:
	current_hp = cur
	max_hp = maxi(1, mx)
	has_vitals = true
	if _hp_bar_fill != null:
		var ratio := clampf(float(current_hp) / float(max_hp), 0.0, 1.0)
		_hp_bar_fill.scale.x = maxf(0.001, ratio)


func trigger_attack_animation() -> void:
	trigger_skill_animation(0)


## Dispara animacao de personagem + efeito visual 3D dedicado para cada uma das 6 skills (0..5)
## ou cura (-1). Funciona A QUALQUER MOMENTO (com ou sem alvo)!
func trigger_skill_animation(skill_id: int) -> void:
	if skill_id == -1:
		_spawn_heal_aura_vfx()
		return

	_active_skill_anim = skill_id + 1
	match skill_id:
		0: # [1] Golpe Basico / Espada
			_skill_duration = 0.36
			_spawn_slash_arc_vfx(Color(1.0, 0.86, 0.34), 1.65, 0.0)
		1: # [2] Corte Giratorio (Whirlwind 360)
			_skill_duration = 0.58
			_spawn_whirlwind_vfx()
			camera_shake_requested.emit(0.14, 0.22)
		2: # [3] Quebra-Terra / Impacto Flamejante (Jump Slam)
			_skill_duration = 0.62
			_spawn_fire_slam_vfx()
			camera_shake_requested.emit(0.28, 0.32)
		3: # [4] Lamina das Sombras (Twin Shadow X-Slash)
			_skill_duration = 0.44
			_spawn_shadow_strike_vfx()
			camera_shake_requested.emit(0.16, 0.20)
		4: # [5] Tempestade Arcana (Arcane Rune Nova)
			_skill_duration = 0.68
			_spawn_arcane_nova_vfx()
			camera_shake_requested.emit(0.22, 0.30)
		_: # [6] Juizo Mitico / Furia Draconica (Heavenly Pillar)
			_skill_duration = 0.85
			_spawn_mythic_judgment_vfx()
			camera_shake_requested.emit(0.42, 0.48)

	_skill_timer = _skill_duration
	if _anim_player != null:
		_play_best_anim(["attack", "Attack", "slash", "Slash", "punch", "cast", "Cast"])


func trigger_hit_recoil() -> void:
	_hit_flash_timer = 0.16


func spawn_floating_damage(text: String, color: Color, is_crit: bool = false) -> void:
	var lbl := Label3D.new()
	lbl.text = text
	lbl.position = Vector3(randf_range(-0.42, 0.42), 2.35 if not is_boss else 3.5, randf_range(-0.28, 0.28))
	lbl.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	lbl.no_depth_test = true
	lbl.font_size = 64 if is_crit else 44
	lbl.outline_size = 14 if is_crit else 10
	lbl.modulate = color
	lbl.outline_modulate = Color(0.05, 0.02, 0.01, 1.0)
	lbl.scale = Vector3.ONE * (1.55 if is_crit else 1.15)
	add_child(lbl)

	var tw := create_tween()
	tw.set_parallel(true)
	tw.tween_property(lbl, "scale", Vector3.ONE * (1.05 if is_crit else 0.92), 0.18).set_ease(Tween.EASE_OUT)
	tw.tween_property(lbl, "position:y", lbl.position.y + (1.75 if is_crit else 1.35), 0.95).set_ease(Tween.EASE_OUT)
	tw.tween_property(lbl, "modulate:a", 0.0, 0.85).set_delay(0.30)
	tw.chain().tween_callback(lbl.queue_free)


func spawn_vfx_burst(color: Color, radius: float = 1.0) -> void:
	var p := GPUParticles3D.new()
	p.position = Vector3(0.0, 1.15, 0.0)
	p.amount = 28
	p.lifetime = 0.52
	p.one_shot = true
	p.explosiveness = 0.92
	var pm := ParticleProcessMaterial.new()
	pm.direction = Vector3(0.0, 1.0, 0.0)
	pm.spread = 180.0
	pm.initial_velocity_min = 2.4 * radius
	pm.initial_velocity_max = 5.4 * radius
	pm.gravity = Vector3(0.0, -3.5, 0.0)
	pm.scale_min = 0.10
	pm.scale_max = 0.26
	pm.color = color
	p.process_material = pm
	var qm := SphereMesh.new()
	qm.radius = 0.12
	var mat := StandardMaterial3D.new()
	mat.albedo_color = color
	mat.emission_enabled = true
	mat.emission = color
	mat.emission_energy_multiplier = 3.2
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	qm.material = mat
	p.draw_pass_1 = qm
	add_child(p)
	p.emitting = true
	get_tree().create_timer(0.8).timeout.connect(p.queue_free)


# =============================================================================
# EFEITOS VISUAIS 3D DEDICADOS POR SKILL (Estilo Avatara / Lineage 2)
# =============================================================================

func _spawn_slash_arc_vfx(color: Color, radius: float, tilt: float) -> void:
	var arc := MeshInstance3D.new()
	var tm := TorusMesh.new()
	tm.inner_radius = radius * 0.72
	tm.outer_radius = radius
	arc.mesh = tm
	arc.position = Vector3(0.0, 1.15, 0.0)
	arc.rotation = Vector3(0.18 + tilt, _model_root.rotation.y, 0.28)
	var mat := _make_vfx_mat(color, 3.6)
	arc.material_override = mat
	add_child(arc)
	spawn_vfx_burst(color, 0.9)

	var tw := create_tween()
	tw.set_parallel(true)
	tw.tween_property(arc, "rotation:y", arc.rotation.y - 2.2, 0.28)
	tw.tween_property(arc, "scale", Vector3(1.35, 1.0, 1.35), 0.28)
	tw.tween_property(mat, "albedo_color:a", 0.0, 0.28)
	tw.chain().tween_callback(arc.queue_free)


func _spawn_whirlwind_vfx() -> void:
	for k in range(2):
		var ring := MeshInstance3D.new()
		var tm := TorusMesh.new()
		tm.inner_radius = 1.35 + float(k) * 0.55
		tm.outer_radius = 1.95 + float(k) * 0.55
		ring.mesh = tm
		ring.position = Vector3(0.0, 0.95 + float(k) * 0.45, 0.0)
		var col: Color = Color(1.0, 0.84, 0.28) if k == 0 else Color(0.55, 0.88, 1.0)
		var mat := _make_vfx_mat(col, 3.8)
		ring.material_override = mat
		add_child(ring)

		var tw := create_tween()
		tw.set_parallel(true)
		tw.tween_property(ring, "rotation:y", TAU * (1.8 if k == 0 else -1.8), 0.55)
		tw.tween_property(ring, "scale", Vector3(1.45, 1.0, 1.45), 0.55)
		tw.tween_property(mat, "albedo_color:a", 0.0, 0.55)
		tw.chain().tween_callback(ring.queue_free)
	spawn_vfx_burst(Color(1.0, 0.82, 0.30), 1.6)


func _spawn_fire_slam_vfx() -> void:
	# Onda de choque flamejante expansiva no chao + pilar de fogo
	_spawn_ground_shockwave(Color(1.0, 0.38, 0.08), 0.5, 4.6, 0.55)
	_spawn_energy_pillar(Color(1.0, 0.42, 0.10), 1.45, 5.2, 0.48)
	spawn_vfx_burst(Color(1.0, 0.45, 0.12), 2.1)


func _spawn_shadow_strike_vfx() -> void:
	_spawn_slash_arc_vfx(Color(0.72, 0.22, 1.0), 1.95, 0.42)
	_spawn_slash_arc_vfx(Color(1.0, 0.18, 0.42), 1.85, -0.42)
	_spawn_ground_shockwave(Color(0.58, 0.16, 0.95), 0.4, 3.4, 0.40)


func _spawn_arcane_nova_vfx() -> void:
	_spawn_ground_shockwave(Color(0.52, 0.34, 1.0), 0.6, 5.4, 0.65)
	_spawn_ground_shockwave(Color(0.28, 0.88, 1.0), 0.4, 4.0, 0.55)
	_spawn_energy_pillar(Color(0.58, 0.38, 1.0), 1.6, 7.2, 0.60)
	spawn_vfx_burst(Color(0.42, 0.82, 1.0), 2.2)


func _spawn_mythic_judgment_vfx() -> void:
	# Pilar celestial dourado-rubro + 3 ondas de choque expansivas
	_spawn_energy_pillar(Color(1.0, 0.82, 0.26), 2.1, 12.0, 0.82)
	_spawn_energy_pillar(Color(1.0, 0.26, 0.18), 1.15, 11.0, 0.72)
	_spawn_ground_shockwave(Color(1.0, 0.84, 0.24), 0.6, 6.8, 0.78)
	_spawn_ground_shockwave(Color(1.0, 0.28, 0.16), 0.4, 5.2, 0.62)
	spawn_vfx_burst(Color(1.0, 0.86, 0.30), 2.8)


func _spawn_heal_aura_vfx() -> void:
	_spawn_ground_shockwave(Color(0.24, 0.98, 0.50), 0.6, 2.8, 0.65)
	_spawn_energy_pillar(Color(0.28, 0.96, 0.54), 1.1, 3.6, 0.58)
	spawn_vfx_burst(Color(0.40, 1.0, 0.62), 1.4)


func _spawn_ground_shockwave(color: Color, r_start: float, r_end: float, dur: float) -> void:
	var ring := MeshInstance3D.new()
	var tm := TorusMesh.new()
	tm.inner_radius = 0.78
	tm.outer_radius = 1.0
	ring.mesh = tm
	ring.position = Vector3(0.0, 0.14, 0.0)
	ring.scale = Vector3(r_start, 0.35, r_start)
	var mat := _make_vfx_mat(color, 3.8)
	ring.material_override = mat
	add_child(ring)

	var tw := create_tween()
	tw.set_parallel(true)
	tw.tween_property(ring, "scale", Vector3(r_end, 0.25, r_end), dur).set_ease(Tween.EASE_OUT)
	tw.tween_property(mat, "albedo_color:a", 0.0, dur)
	tw.chain().tween_callback(ring.queue_free)


func _spawn_energy_pillar(color: Color, radius: float, height: float, dur: float) -> void:
	var pil := MeshInstance3D.new()
	var cm := CylinderMesh.new()
	cm.top_radius = radius * 0.7
	cm.bottom_radius = radius
	cm.height = height
	pil.mesh = cm
	pil.position = Vector3(0.0, height * 0.5, 0.0)
	var mat := _make_vfx_mat(color, 4.2)
	mat.albedo_color.a = 0.68
	pil.material_override = mat
	add_child(pil)

	var tw := create_tween()
	tw.set_parallel(true)
	tw.tween_property(pil, "scale", Vector3(1.4, 1.15, 1.4), dur).set_ease(Tween.EASE_OUT)
	tw.tween_property(mat, "albedo_color:a", 0.0, dur)
	tw.chain().tween_callback(pil.queue_free)


func _make_vfx_mat(color: Color, emission_power: float) -> StandardMaterial3D:
	var mat := StandardMaterial3D.new()
	mat.albedo_color = Color(color.r, color.g, color.b, 0.86)
	mat.emission_enabled = true
	mat.emission = color
	mat.emission_energy_multiplier = emission_power
	mat.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	mat.cull_mode = BaseMaterial3D.CULL_DISABLED
	return mat


# =============================================================================
# LOOP DE ANIMACAO EM TEMPO REAL (Idle Heroico, Corrida, 6 Skills, Recuo)
# =============================================================================

func _process(delta: float) -> void:
	_idle_time += delta

	var dist := position.distance_to(target_position)
	var moving := dist > 0.08
	if dist > 0.004:
		var lerp_speed := 15.0 if is_local_player else 11.0
		position = position.lerp(target_position, clampf(delta * lerp_speed, 0.0, 1.0))

	_model_root.rotation.y = lerp_angle(_model_root.rotation.y, target_yaw, clampf(delta * 14.0, 0.0, 1.0))

	if _target_ring != null and _target_ring.visible:
		_target_ring.rotation.y += delta * 2.2
	if _boss_aura_ring != null:
		_boss_aura_ring.rotation.y -= delta * 1.4
		var pulse := 1.0 + sin(_idle_time * 3.8) * 0.08
		_boss_aura_ring.scale = Vector3(pulse, 1.0, pulse)

	if _hit_flash_timer > 0.0:
		_hit_flash_timer = maxf(0.0, _hit_flash_timer - delta)
		_model_root.position.z = -sin((_hit_flash_timer / 0.16) * PI) * 0.22
	else:
		_model_root.position.z = lerpf(_model_root.position.z, 0.0, clampf(delta * 12.0, 0.0, 1.0))

	if _skill_timer > 0.0:
		_skill_timer = maxf(0.0, _skill_timer - delta)
		if _skill_timer <= 0.0:
			_active_skill_anim = 0

	# 1. Se tiver AnimationPlayer (modelo Mixamo .glb), toca animacao real
	if _anim_player != null:
		if _skill_timer <= 0.0:
			if moving:
				_play_best_anim(["run", "Run", "walk", "Walk"])
			else:
				_play_best_anim(["idle", "Idle", "standing"])
		return

	# 2. Animacao para monstros GLB sem AnimationPlayer (Goblin / Rei Goblin)
	if _torso_pivot == null:
		if entity_type == MmoNetClient.TYPE_MONSTER:
			if _skill_timer > 0.0:
				var p: float = 1.0 - (_skill_timer / maxf(0.01, _skill_duration))
				_model_root.position.y = sin(p * PI) * 0.38
				_model_root.rotation.x = sin(p * PI) * 0.42
			elif moving:
				_walk_phase += delta * 11.0
				_model_root.position.y = absf(sin(_walk_phase)) * 0.16
				_model_root.rotation.x = 0.16
				_model_root.rotation.z = sin(_walk_phase) * 0.08
			else:
				_model_root.position.y = sin(_idle_time * 3.2) * 0.04
				_model_root.rotation.x = lerpf(_model_root.rotation.x, 0.0, delta * 8.0)
				_model_root.rotation.z = lerpf(_model_root.rotation.z, 0.0, delta * 8.0)
		return

	# 3. Animacao completa do Heroi Esculpido estilo Avatara (Idle, Corrida e 6 Skills!)
	_walk_blend = lerpf(_walk_blend, 1.0 if moving else 0.0, clampf(delta * 10.0, 0.0, 1.0))
	if moving:
		_walk_phase += delta * 11.2

	var swing := sin(_walk_phase) * 0.68 * _walk_blend
	_left_leg.rotation.x = swing
	_right_leg.rotation.x = -swing
	_left_arm.rotation.x = -swing * 0.72 + 0.15
	_left_arm.rotation.z = 0.14

	var breath := sin(_idle_time * 2.8) * 0.024
	_hip_root.position.y = absf(sin(_walk_phase)) * 0.07 * _walk_blend
	_torso_pivot.position.y = 0.90 + breath
	_torso_pivot.rotation = Vector3(0.16 * _walk_blend, 0.0, 0.0)

	# Capa balancando no vento / corrida
	if _cape_pivot != null:
		_cape_pivot.rotation.x = 0.14 + _walk_blend * 0.42 + sin(_idle_time * 4.5) * (0.06 + _walk_blend * 0.10)

	# Pose de combate padrao ou animacao da skill ativa!
	if _active_skill_anim > 0 and _skill_duration > 0.0:
		var t: float = 1.0 - (_skill_timer / _skill_duration)
		match _active_skill_anim:
			1: # [1] Corte Diagonal de Espada
				var arc: float = sin(t * PI)
				_torso_pivot.rotation.y = lerpf(-0.65, 0.75, t)
				_right_arm.rotation.x = lerpf(-2.1, 0.85, t)
				_right_arm.rotation.z = -0.35 * arc
			2: # [2] Corte Giratorio 360 (Whirlwind)
				_torso_pivot.rotation.y = t * TAU * 2.0
				_right_arm.rotation.x = -0.25
				_right_arm.rotation.z = -1.45
				_left_arm.rotation.z = 1.15
				_cape_pivot.rotation.x = 0.85
			3: # [3] Quebra-Terra (Salto + Esmagamento no Chao)
				var jump: float = sin(t * PI)
				_hip_root.position.y = jump * 1.35
				_torso_pivot.rotation.x = lerpf(-0.35, 0.55, t)
				_right_arm.rotation.x = lerpf(-2.85, 0.95, t)
				_left_arm.rotation.x = lerpf(-2.2, 0.4, t)
			4: # [4] Lamina das Sombras (Avanco Agachado Duplo)
				_hip_root.position.y = -0.22 * sin(t * PI)
				_torso_pivot.rotation.x = 0.48
				_torso_pivot.rotation.y = sin(t * TAU) * 0.95
				_right_arm.rotation.x = -1.35 + sin(t * TAU) * 1.1
				_left_arm.rotation.x = -1.10 - sin(t * TAU) * 0.9
			5: # [5] Tempestade Arcana (Canalizacao com Bracos Erguidos)
				_hip_root.position.y = sin(t * PI) * 0.35
				_right_arm.rotation.x = -2.55
				_right_arm.rotation.z = -0.45
				_left_arm.rotation.x = -2.40
				_left_arm.rotation.z = 0.45
				_torso_pivot.rotation.x = -0.18
			_: # [6] Juizo Mitico (Levitacao + Liberacao Celestial)
				_hip_root.position.y = sin(t * PI) * 0.95
				_torso_pivot.rotation.x = lerpf(-0.35, 0.42, t)
				_right_arm.rotation.x = lerpf(-2.95, 0.65, t)
				_left_arm.rotation.x = lerpf(-2.65, 0.35, t)
				_cape_pivot.rotation.x = 0.95
	else:
		# Postura heroica de guarda com a arma pronta
		_right_arm.rotation.x = swing * 0.55 - 0.32
		_right_arm.rotation.z = -0.18


func _find_animation_player(node: Node) -> AnimationPlayer:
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
			if String(a).to_lower().contains(kw.to_lower()):
				if _current_anim != String(a) or not _anim_player.is_playing():
					_current_anim = String(a)
					_anim_player.play(_current_anim, 0.15)
				return
