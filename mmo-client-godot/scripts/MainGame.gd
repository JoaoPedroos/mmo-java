extends Node3D

## Controlador principal do cliente MMORPG Godot 4 (estilo Avatara / MIR4 / Lineage 2).
## Conecta no mmo-server Java autoritativo via MmoNetClient, renderiza o mundo medieval 3D,
## entidades animadas, skills livres [1..6], camera 3 modos, minimapa ao vivo e HUD clean.

var net: MmoNetClient
var world: WorldBuilder
var camera_rig: MmoCameraRig
var hud: MmoHud

var _entities: Dictionary = {} # entity_id (String) -> EntityVisual
var _local_player_id: String = ""
var _local_player_name: String = "Paladino"
var _selected_target_id: String = ""
var _offline_mode: bool = false

var _auto_combat: bool = false
var _click_move_dest: Variant = null # Vector3 ou null
var _click_marker: MeshInstance3D

var _move_timer: float = 0.0
var _attack_timer: float = 0.0
var _interact_timer: float = 0.0

var _last_prog: Dictionary = {
	"darksteel": 0, "combat_level": 1, "mining_level": 1, "smith_level": 1,
	"weapon_refine": 0, "attack_power": 24, "potions": 3, "skills": [0, 1, 2, 3, 4, 5]
}


func _ready() -> void:
	world = WorldBuilder.new()
	world.name = "WorldBuilder"
	add_child(world)

	camera_rig = MmoCameraRig.new()
	camera_rig.name = "CameraRig"
	add_child(camera_rig)

	net = MmoNetClient.new()
	net.name = "MmoNetClient"
	add_child(net)

	hud = MmoHud.new()
	hud.name = "MmoHud"
	add_child(hud)

	_build_click_marker()
	_wire_network_signals()
	_wire_hud_signals()


func _build_click_marker() -> void:
	_click_marker = MeshInstance3D.new()
	var torus := TorusMesh.new()
	torus.inner_radius = 0.36
	torus.outer_radius = 0.46
	_click_marker.mesh = torus
	var mat := StandardMaterial3D.new()
	mat.albedo_color = Color(0.98, 0.86, 0.34)
	mat.emission_enabled = true
	mat.emission = Color(0.98, 0.84, 0.28)
	mat.emission_energy_multiplier = 2.6
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	_click_marker.material_override = mat
	_click_marker.visible = false
	add_child(_click_marker)


func _wire_network_signals() -> void:
	net.disconnected_from_server.connect(func(reason: String):
		hud.show_login_status(reason)
		hud.push_chat_or_system("Sistema", reason)
	)
	net.login_success.connect(func(player_id: String, spawn_pos: Vector3, yaw: float, _server_tick: int):
		_local_player_id = player_id
		_offline_mode = false
		hud.hide_login_overlay()
		_spawn_or_update_entity(player_id, MmoNetClient.TYPE_PLAYER, _local_player_name, spawn_pos, yaw)
		hud.push_chat_or_system("Sistema", "Conectado ao servidor autoritativo! Bem-vindo, %s." % _local_player_name)
	)
	net.entity_spawned.connect(func(eid: String, etype: int, ename: String, pos: Vector3, yaw: float, _state: int):
		_spawn_or_update_entity(eid, etype, ename, pos, yaw)
	)
	net.entity_despawned.connect(func(eid: String):
		if _entities.has(eid):
			var node: EntityVisual = _entities[eid]
			node.queue_free()
			_entities.erase(eid)
		if _selected_target_id == eid:
			_selected_target_id = ""
	)
	net.entity_position_updated.connect(func(eid: String, pos: Vector3, yaw: float):
		if _entities.has(eid):
			_entities[eid].apply_server_position(pos, yaw)
	)
	net.entity_vitals_updated.connect(func(eid: String, cur_hp: int, max_hp: int):
		if _entities.has(eid):
			var ent: EntityVisual = _entities[eid]
			var prev := ent.current_hp
			ent.update_vitals(cur_hp, max_hp)
			if eid == _local_player_id and prev > 0 and cur_hp > prev:
				var gained := cur_hp - prev
				ent.spawn_floating_damage("+%d" % gained, Color(0.32, 0.98, 0.48), false)
				if gained >= 25:
					ent.spawn_vfx_burst(Color(0.28, 0.98, 0.52), 1.3)
	)
	net.combat_hit_received.connect(func(atk_id: String, tgt_id: String, skill_id: int, dmg: int, rem_hp: int):
		if atk_id == _local_player_id:
			hud.trigger_skill_cd(skill_id)
		elif _entities.has(atk_id):
			_entities[atk_id].trigger_skill_animation(clampi(skill_id, 0, 5))
		var atk_name: String = str(_entities[atk_id].display_name) if _entities.has(atk_id) else "Entidade"
		var tgt_name: String = str(_entities[tgt_id].display_name) if _entities.has(tgt_id) else "Alvo"
		if dmg <= 0:
			if _entities.has(tgt_id):
				var tgt_miss: EntityVisual = _entities[tgt_id]
				tgt_miss.spawn_floating_damage("ESQUIVA!", Color(0.68, 0.90, 1.0), false)
			hud.push_chat_or_system("Combate", "%s -> %s ESQUIVA!" % [atk_name, tgt_name])
			return
		if _entities.has(tgt_id):
			var tgt: EntityVisual = _entities[tgt_id]
			var is_skill := skill_id > 0
			var col := Color(1.0, 0.28, 0.26) if tgt.is_local_player else (Color(1.0, 0.86, 0.22) if is_skill else Color.WHITE)
			tgt.trigger_hit_recoil()
			tgt.spawn_floating_damage(("CRIT %d" % dmg) if is_skill else ("-%d" % dmg), col, is_skill)
			tgt.spawn_vfx_burst(Color(0.70, 0.44, 1.0) if is_skill else Color(1.0, 0.82, 0.30), 1.25 if is_skill else 0.85)
		hud.push_chat_or_system("Combate", "%s -> %s -%d HP (%d)" % [atk_name, tgt_name, dmg, rem_hp])
	)
	net.chat_message_received.connect(func(sender: String, msg: String):
		hud.push_chat_or_system(sender, msg)
		if msg.contains("[CLASSE] Agora voce e ") and _entities.has(_local_player_id):
			_entities[_local_player_id].set_class_appearance(hud._current_class)
	)
	net.player_progression_updated.connect(func(prog: Dictionary):
		_last_prog = prog
	)


func _wire_hud_signals() -> void:
	hud.login_requested.connect(func(host: String, port: int, pname: String):
		_local_player_name = pname if not pname.is_empty() else "Heroi"
		_clear_all_entities()
		net.connect_to_server(host, port, _local_player_name)
	)
	hud.offline_requested.connect(func(pname: String):
		_local_player_name = pname if not pname.is_empty() else "Heroi"
		_offline_mode = true
		_clear_all_entities()
		_local_player_id = "offline-hero"
		_spawn_or_update_entity(_local_player_id, MmoNetClient.TYPE_PLAYER, _local_player_name, Vector3.ZERO, 0.0)
		_spawn_or_update_entity("offline-smith", MmoNetClient.TYPE_NPC, "Ferreiro", Vector3(-4.0, 0.0, -4.0), 0.78)
		_spawn_or_update_entity("offline-goblin", MmoNetClient.TYPE_MONSTER, "Goblin", Vector3(10.0, 0.0, -10.0), -0.6)
		_spawn_or_update_entity("offline-boss", MmoNetClient.TYPE_MONSTER, "Rei Goblin", Vector3(24.0, 0.0, -22.0), -2.35)
		_spawn_or_update_entity("offline-ore", MmoNetClient.TYPE_RESOURCE_NODE, "Aco Sombrio", Vector3(-10.0, 0.0, -8.0), 0.0)
		hud.push_chat_or_system("Sistema", "Preview Offline ativo! Teste todas as skills [1..6] e [Q] livremente.")
	)
	hud.slash_command_requested.connect(func(cmd: String):
		if net.is_server_connected():
			net.send_chat_message(_local_player_name, cmd)
		else:
			hud.push_chat_or_system("Sistema", "Conecte ao servidor para usar comandos (%s)." % cmd)
	)
	hud.chat_submitted.connect(func(text: String):
		if net.is_server_connected():
			net.send_chat_message(_local_player_name, text)
		else:
			hud.push_chat_or_system(_local_player_name, text)
	)
	hud.skill_clicked.connect(func(slot_idx: int): _try_cast_skill_slot(slot_idx))
	hud.heal_clicked.connect(func(): _try_use_heal())
	hud.auto_toggled.connect(func(): _toggle_auto_combat())
	hud.camera_cycle_clicked.connect(func(): camera_rig.cycle_mode())


func _clear_all_entities() -> void:
	for e in _entities.values():
		e.queue_free()
	_entities.clear()
	_selected_target_id = ""
	_click_move_dest = null


func _spawn_or_update_entity(eid: String, etype: int, ename: String, pos: Vector3, yaw: float) -> void:
	if _entities.has(eid):
		_entities[eid].apply_server_position(pos, yaw)
		return
	var vis := EntityVisual.new()
	vis.setup(eid, etype, ename, eid == _local_player_id, pos, yaw)
	if eid == _local_player_id:
		vis.camera_shake_requested.connect(camera_rig.shake)
	add_child(vis)
	_entities[eid] = vis


func _unhandled_input(event: InputEvent) -> void:
	if hud.is_modal_open():
		if event is InputEventKey and event.pressed and event.keycode == KEY_ESCAPE:
			hud.close_modal()
		return

	if hud.is_chat_focused():
		return

	camera_rig.handle_mouse_input(event)

	if event is InputEventMouseButton and event.pressed and event.button_index == MOUSE_BUTTON_LEFT:
		var hit: Variant = camera_rig.raycast_ground(event.position)
		if hit != null:
			_handle_left_click_world(hit)
		return

	if event is InputEventKey and event.pressed and not event.echo:
		match event.keycode:
			KEY_ENTER, KEY_KP_ENTER:
				hud.open_chat_input()
			KEY_V:
				camera_rig.cycle_mode()
			KEY_B:
				_toggle_auto_combat()
			KEY_C:
				hud.toggle_modal("CLASSES")
			KEY_I:
				hud.toggle_modal("FORGE")
			KEY_M:
				hud.toggle_modal("MARKET")
			KEY_Q:
				_try_use_heal()
			KEY_E:
				_try_interact_nearest()
			KEY_1, KEY_SPACE:
				_try_cast_skill_slot(0)
			KEY_2:
				_try_cast_skill_slot(1)
			KEY_3:
				_try_cast_skill_slot(2)
			KEY_4:
				_try_cast_skill_slot(3)
			KEY_5:
				_try_cast_skill_slot(4)
			KEY_6:
				_try_cast_skill_slot(5)


func _handle_left_click_world(ground_pos: Vector3) -> void:
	var picked := _find_entity_near(ground_pos, 2.2)
	if picked != null:
		_set_selected_target(picked.entity_id)
		_click_move_dest = picked.position
		_click_marker.visible = false
		return

	_set_selected_target("")
	_auto_combat = false
	_click_move_dest = ground_pos
	_click_marker.position = Vector3(ground_pos.x, 0.08, ground_pos.z)
	_click_marker.visible = true


func _set_selected_target(eid: String) -> void:
	if _entities.has(_selected_target_id):
		_entities[_selected_target_id].set_targeted(false)
	_selected_target_id = eid
	if _entities.has(_selected_target_id):
		_entities[_selected_target_id].set_targeted(true)


func _toggle_auto_combat() -> void:
	_auto_combat = not _auto_combat
	if _auto_combat:
		_click_move_dest = null
	hud.push_chat_or_system("Sistema", "[AUTO] Combate Automatico %s." % ("ATIVADO" if _auto_combat else "DESATIVADO"))


func _process(delta: float) -> void:
	var local: EntityVisual = _entities.get(_local_player_id, null)
	if local == null:
		return

	camera_rig.set_follow_target(local.position)
	hud.update_hero_state(_local_player_name, local.current_hp, local.max_hp, _last_prog, camera_rig.mode_label(), _auto_combat)

	var map_list: Array[Dictionary] = []
	for e: EntityVisual in _entities.values():
		if e.is_local_player:
			continue
		map_list.append({"pos": e.position, "type": e.entity_type, "boss": e.is_boss})
	hud.update_minimap(local.position, local.target_yaw, map_list)

	var sel: EntityVisual = _entities.get(_selected_target_id, null)
	var nearest_mon := _find_nearest_by_type(local.position, MmoNetClient.TYPE_MONSTER, 16.0)
	hud.update_target(sel if (sel != null and sel.has_vitals) else nearest_mon)

	var near_inter := _find_nearest_interactable(local.position, 3.6)
	if near_inter != null:
		if near_inter.is_boss_chest:
			hud.set_interact_prompt("[E] ABRIR BAU DO WORLD BOSS!")
		elif near_inter.entity_type == MmoNetClient.TYPE_NPC:
			hud.set_interact_prompt("[E] REFINAR ARMA NO MESTRE FERREIRO")
		else:
			hud.set_interact_prompt("[E] MINERAR ACO SOMBRIO")
	else:
		hud.set_interact_prompt("")

	if _click_marker.visible:
		_click_marker.rotation.y += delta * 2.5

	if hud.is_modal_open() or hud.is_chat_focused():
		return

	# Movimento manual WASD
	var move_dir := Vector3.ZERO
	if Input.is_key_pressed(KEY_W): move_dir += camera_rig.get_forward_xz()
	if Input.is_key_pressed(KEY_S): move_dir -= camera_rig.get_forward_xz()
	if Input.is_key_pressed(KEY_D): move_dir += camera_rig.get_right_xz()
	if Input.is_key_pressed(KEY_A): move_dir -= camera_rig.get_right_xz()

	if move_dir.length_squared() > 0.001:
		move_dir = move_dir.normalized()
		_click_move_dest = null
		_click_marker.visible = false
		if _auto_combat:
			_auto_combat = false
		if _offline_mode:
			var np := local.position + move_dir * (7.0 * delta)
			np.x = clampf(np.x, -39.5, 39.5)
			np.z = clampf(np.z, -39.5, 39.5)
			local.apply_server_position(np, atan2(move_dir.x, move_dir.z))
		else:
			_move_timer += delta
			if _move_timer >= 0.05:
				_move_timer = 0.0
				net.send_move_request(local.target_position + move_dir * 0.55)
		return

	# Click-to-Move ou Auto-Combate
	_move_timer += delta
	_attack_timer += delta
	_interact_timer += delta

	if _click_move_dest != null:
		var dest: Vector3 = _click_move_dest
		var diff := Vector3(dest.x - local.position.x, 0.0, dest.z - local.position.z)
		if diff.length() <= 0.35:
			_click_move_dest = null
			_click_marker.visible = false
		elif _offline_mode:
			var d := diff.normalized()
			local.apply_server_position(local.position + d * (7.0 * delta), atan2(d.x, d.z))
		elif _move_timer >= 0.05:
			_move_timer = 0.0
			var step := diff.normalized() * minf(0.65, diff.length())
			net.send_move_request(local.position + step)
	elif _auto_combat and net.is_server_connected():
		if local.has_vitals and float(local.current_hp) / float(local.max_hp) <= 0.55 and _interact_timer >= 0.4:
			_interact_timer = 0.0
			_try_use_heal()
		var target := _find_nearest_by_type(local.position, MmoNetClient.TYPE_MONSTER, 35.0)
		if target != null:
			var diff := Vector3(target.position.x - local.position.x, 0.0, target.position.z - local.position.z)
			if diff.length() > 2.25 and _move_timer >= 0.05:
				_move_timer = 0.0
				net.send_move_request(local.position + diff.normalized() * 0.65)
			elif diff.length() <= 2.6 and _attack_timer >= 0.22:
				_attack_timer = 0.0
				net.send_attack_request(target.entity_id, 0)


func _try_cast_skill_slot(slot_idx: int) -> void:
	var local: EntityVisual = _entities.get(_local_player_id, null)
	if local == null:
		return
	var clamped_slot: int = clampi(slot_idx, 0, 5)
	if hud.is_skill_on_cooldown(clamped_slot):
		return

	var target: EntityVisual = _entities.get(_selected_target_id, null)
	if target == null or target.entity_type != MmoNetClient.TYPE_MONSTER or target.position.distance_to(local.position) > 6.5:
		target = _find_nearest_by_type(local.position, MmoNetClient.TYPE_MONSTER, 6.5)
	if target != null:
		var look_d := Vector3(target.position.x - local.position.x, 0.0, target.position.z - local.position.z)
		if look_d.length() > 0.05:
			local.target_yaw = atan2(look_d.x, look_d.z)

	# Dispara animacao 3D + VFX da skill A QUALQUER MOMENTO (mesmo sem Goblin por perto!)
	local.trigger_skill_animation(clamped_slot)
	hud.trigger_skill_cd(clamped_slot)

	if _offline_mode:
		if target != null and target.position.distance_to(local.position) <= 5.5:
			var dmg_preview: int = 240 + clamped_slot * 485
			var is_crit: bool = clamped_slot > 0
			target.trigger_hit_recoil()
			target.spawn_floating_damage(("CRIT %d" % dmg_preview) if is_crit else ("-%d" % dmg_preview), Color(1.0, 0.86, 0.22) if is_crit else Color.WHITE, is_crit)
		return

	if target != null and target.position.distance_to(local.position) <= 5.0 and net.is_server_connected():
		var skills: Array = _last_prog.get("skills", [0])
		var server_skill_id: int = int(skills[clamped_slot]) if clamped_slot < skills.size() else 0
		net.send_attack_request(target.entity_id, server_skill_id)


func _try_use_heal() -> void:
	var local: EntityVisual = _entities.get(_local_player_id, null)
	if local != null:
		local.trigger_skill_animation(-1)
	if net.is_server_connected() and not _local_player_id.is_empty():
		net.send_interact_request(_local_player_id)


func _try_interact_nearest() -> void:
	var local: EntityVisual = _entities.get(_local_player_id, null)
	if local == null or not net.is_server_connected():
		return
	var target := _find_nearest_interactable(local.position, 3.6)
	if target != null:
		net.send_interact_request(target.entity_id)


func _find_entity_near(pos: Vector3, max_r: float) -> EntityVisual:
	var best: EntityVisual = null
	var best_d := max_r
	for e: EntityVisual in _entities.values():
		if e.is_local_player or e.entity_type == MmoNetClient.TYPE_PLAYER:
			continue
		var d := Vector2(e.position.x - pos.x, e.position.z - pos.z).length()
		if d < best_d:
			best_d = d
			best = e
	return best


func _find_nearest_by_type(from_pos: Vector3, etype: int, max_r: float) -> EntityVisual:
	var best: EntityVisual = null
	var best_d := max_r
	for e: EntityVisual in _entities.values():
		if e.entity_type != etype:
			continue
		var d := from_pos.distance_to(e.position)
		if d < best_d:
			best_d = d
			best = e
	return best


func _find_nearest_interactable(from_pos: Vector3, max_r: float) -> EntityVisual:
	var best: EntityVisual = null
	var best_d := max_r
	for e: EntityVisual in _entities.values():
		if e.entity_type != MmoNetClient.TYPE_NPC and e.entity_type != MmoNetClient.TYPE_RESOURCE_NODE:
			continue
		var d := from_pos.distance_to(e.position)
		if d < best_d:
			best_d = d
			best = e
	return best
