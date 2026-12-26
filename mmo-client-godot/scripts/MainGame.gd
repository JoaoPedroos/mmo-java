extends Node3D

## Cena principal do Cliente Godot 4 (mmo-client-godot).
## Conecta no mmo-server autoritativo em Java 21 + Netty usando o mesmo protocolo binario.

var net: MmoNetClient
var world_builder: WorldBuilder
var camera_rig: MmoCameraRig
var hud: MmoHud

var _entities: Dictionary = {} # entity_id -> EntityVisual
var _local_player_id: String = ""
var _local_player_name: String = "Heroi"
var _offline_mode: bool = false
var _last_prog: Dictionary = {}

var _selected_target_id: String = ""
var _click_move_dest: Variant = null
var _click_marker: MeshInstance3D
var _auto_combat: bool = false

var _move_timer: float = 0.0
var _attack_timer: float = 0.0
var _interact_timer: float = 0.0


func _ready() -> void:
	world_builder = WorldBuilder.new()
	world_builder.name = "World"
	add_child(world_builder)
	world_builder.build_world()

	camera_rig = MmoCameraRig.new()
	camera_rig.name = "CameraRig"
	add_child(camera_rig)

	_build_click_marker()

	net = MmoNetClient.new()
	net.name = "MmoNetClient"
	add_child(net)
	_wire_network_signals()

	hud = MmoHud.new()
	hud.name = "MmoHud"
	add_child(hud)
	_wire_hud_signals()


func _build_click_marker() -> void:
	var torus := TorusMesh.new()
	torus.inner_radius = 0.36
	torus.outer_radius = 0.48
	var mat := StandardMaterial3D.new()
	mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	mat.albedo_color = Color(0.98, 0.86, 0.32)
	mat.emission_enabled = true
	mat.emission = Color(1.0, 0.84, 0.25)
	mat.emission_energy_multiplier = 2.4
	_click_marker = MeshInstance3D.new()
	_click_marker.mesh = torus
	_click_marker.material_override = mat
	_click_marker.visible = false
	add_child(_click_marker)


func _wire_network_signals() -> void:
	net.disconnected_from_server.connect(func(reason: String):
		hud.set_login_status(reason)
		hud.push_chat_or_system("Sistema", reason)
	)
	net.login_success.connect(func(player_id: String, spawn_pos: Vector3, spawn_yaw: float, _tick: int):
		_local_player_id = player_id
		_offline_mode = false
		hud.hide_login()
		_spawn_or_update_entity(player_id, MmoNetClient.TYPE_PLAYER, _local_player_name, spawn_pos, spawn_yaw)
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
				ent.spawn_floating_damage("+%d HP" % gained, Color(0.32, 0.98, 0.48))
				if gained >= 25:
					ent.spawn_vfx_burst(Color(0.28, 0.98, 0.52), 1.3)
	)
	net.combat_hit_received.connect(func(atk_id: String, tgt_id: String, skill_id: int, dmg: int, rem_hp: int):
		if atk_id == _local_player_id:
			hud.trigger_skill_cd(skill_id)
		elif _entities.has(atk_id):
			_entities[atk_id].trigger_skill_animation(clampi(skill_id, 0, 5))
		if _entities.has(tgt_id):
			var tgt: EntityVisual = _entities[tgt_id]
			var is_skill := skill_id > 0
			var col := Color(1.0, 0.28, 0.26) if tgt.is_local_player else (Color(1.0, 0.86, 0.24) if is_skill else Color.WHITE)
			tgt.trigger_hit_recoil()
			tgt.spawn_floating_damage("-%d%s" % [dmg, "!" if is_skill else ""], col)
			tgt.spawn_vfx_burst(Color(0.70, 0.44, 1.0) if is_skill else Color(1.0, 0.82, 0.30), 1.25 if is_skill else 0.85)
		var atk_name: String = str(_entities[atk_id].display_name) if _entities.has(atk_id) else "Entidade"
		var tgt_name: String = str(_entities[tgt_id].display_name) if _entities.has(tgt_id) else "Alvo"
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
		hud.push_chat_or_system("Sistema", "Preview Offline ativo! Inicie :mmo-server:run para jogar online.")
	)
	hud.slash_command_requested.connect(func(cmd: String):
		if net.is_server_connected():
			net.send_chat_message(_local_player_name, cmd)
		else:
			hud.push_chat_or_system("Sistema", "Conecte ao servidor para usar comandos (%s)." % cmd)
	)
	hud.skill_slot_clicked.connect(func(slot_idx: int): _try_cast_skill_slot(slot_idx))
	hud.heal_clicked.connect(func(): _try_use_heal())
	hud.auto_combat_clicked.connect(func(): _toggle_auto_combat())
	hud.camera_cycle_clicked.connect(func():
		camera_rig.cycle_mode()
		hud.update_auto_and_cam(_auto_combat, camera_rig.mode_label())
	)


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
		vis.camera_shake_requested.connect(cam_rig.shake)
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
			_handle_world_click(hit)
		return

	if event is InputEventKey and event.pressed and not event.echo:
		match event.keycode:
			KEY_ENTER, KEY_KP_ENTER:
				hud.focus_chat()
			KEY_V:
				camera_rig.cycle_mode()
				hud.update_auto_and_cam(_auto_combat, camera_rig.mode_label())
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
			KEY_SPACE, KEY_1:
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
			KEY_ESCAPE:
				_select_target("")
				_click_move_dest = null


func _handle_world_click(ground_pos: Vector3) -> void:
	var picked := _find_entity_near(ground_pos, 2.2)
	if picked != null:
		_select_target(picked.entity_id)
		_click_move_dest = null
		return
	_click_move_dest = ground_pos
	_click_marker.position = Vector3(ground_pos.x, 0.06, ground_pos.z)
	_click_marker.visible = true


func _select_target(eid: String) -> void:
	if _entities.has(_selected_target_id):
		_entities[_selected_target_id].set_selected(false)
	_selected_target_id = eid
	if _entities.has(_selected_target_id):
		_entities[_selected_target_id].set_selected(true)


func _toggle_auto_combat() -> void:
	_auto_combat = not _auto_combat
	if _auto_combat:
		_click_move_dest = null
	hud.update_auto_and_cam(_auto_combat, camera_rig.mode_label())
	hud.push_chat_or_system("Sistema", "[AUTO] Combate Automatico %s." % ("ATIVADO" if _auto_combat else "DESATIVADO"))


func _process(delta: float) -> void:
	var local: EntityVisual = _entities.get(_local_player_id, null)
	if local == null:
		return

	camera_rig.set_follow_target(local.position)
	hud.update_coords(local.position)
	hud.update_character_card(_local_player_name, net.is_server_connected(), local.current_hp, local.max_hp, _last_prog)

	var sel: EntityVisual = _entities.get(_selected_target_id, null)
	var nearest_mon := _find_nearest_by_type(local.position, MmoNetClient.TYPE_MONSTER, 16.0)
	hud.update_target_frame(sel if (sel != null and sel.has_vitals) else nearest_mon)

	var near_inter := _find_nearest_interactable(local.position, 3.6)
	if near_inter != null:
		if near_inter.is_boss_chest:
			hud.update_interact_prompt("[E] ABRIR BAU DO WORLD BOSS!")
		elif near_inter.entity_type == MmoNetClient.TYPE_NPC:
			hud.update_interact_prompt("[E] REFINAR ARMA NO MESTRE FERREIRO")
		else:
			hud.update_interact_prompt("[E] MINERAR ACO SOMBRIO")
	else:
		hud.update_interact_prompt("")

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
			hud.update_auto_and_cam(false, camera_rig.mode_label())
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

	# Vira para o alvo se houver um monstro selecionado/proximo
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
			var dmg_preview: int = 24 + clamped_slot * 18
			target.trigger_hit_recoil()
			target.spawn_floating_damage("-%d%s" % [dmg_preview, "!" if clamped_slot > 0 else ""], Color(1.0, 0.86, 0.24) if clamped_slot > 0 else Color.WHITE)
		return

	# Se estiver online e houver monstro ao alcance, envia o ataque autoritativo ao mmo-server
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
	for e in _entities.values():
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
	for e in _entities.values():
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
	for e in _entities.values():
		if e.entity_type != MmoNetClient.TYPE_NPC and e.entity_type != MmoNetClient.TYPE_RESOURCE_NODE:
			continue
		var d := from_pos.distance_to(e.position)
		if d < best_d:
			best_d = d
			best = e
	return best
