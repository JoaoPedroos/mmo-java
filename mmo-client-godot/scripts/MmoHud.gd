class_name MmoHud
extends CanvasLayer

## HUD MMORPG Classica estilo Lineage 2 / Shaiya / Avatara feita com Godot 4 Control Nodes:
## - Tela de Login elegante (Nome do Personagem + IP do Servidor)
## - Card de Status com Retrato Pintado, Barra de HP, CP (Poder de Combate), Classe e Aco Sombrio
## - Target Frame no topo-centro (Alvo selecionado / World Boss)
## - Barra de Acao inferior com Icones Pintados reais ([Q] Pocao + [1..6] Skills + Cooldown + [B] Auto + [V] Cam)
## - Chat & Log de Combate interativo ([Enter])
## - Modais Clicaveis Dark-Gold: [C] Classes & Avatares, [I] Forja & Mochila, [M] Mercado Global

signal login_requested(host: String, port: int, player_name: String)
signal offline_requested(player_name: String)
signal slash_command_requested(cmd: String)
signal skill_slot_clicked(slot_index: int)
signal heal_clicked()
signal auto_combat_clicked()
signal camera_cycle_clicked()

const COL_BG := Color(0.055, 0.062, 0.095, 0.92)
const COL_BG_HEADER := Color(0.11, 0.09, 0.055, 0.96)
const COL_GOLD := Color(0.84, 0.68, 0.28, 0.95)
const COL_GOLD_TEXT := Color(1.0, 0.88, 0.48)
const COL_TEXT := Color(0.94, 0.95, 0.98)

var _login_overlay: ColorRect
var _host_edit: LineEdit
var _name_edit: LineEdit
var _login_status: Label

var _name_lbl: Label
var _cp_lbl: Label
var _class_lbl: Label
var _hp_bar: ProgressBar
var _hp_text: Label
var _stats_lbl: Label

var _target_panel: PanelContainer
var _target_name_lbl: Label
var _target_hp_bar: ProgressBar
var _target_hp_lbl: Label

var _interact_banner: PanelContainer
var _interact_lbl: Label
var _awaken_banner: PanelContainer
var _awaken_lbl: Label
var _awaken_timer: float = 0.0

var _quest_title_lbl: Label
var _quest_body_lbl: Label
var _coords_lbl: Label

var _chat_log: RichTextLabel
var _chat_input: LineEdit

var _skill_buttons: Array[Button] = []
var _skill_cd_overlays: Array[ColorRect] = []
var _skill_cd_labels: Array[Label] = []
var _skill_lock_labels: Array[Label] = []
var _heal_cd_overlay: ColorRect
var _heal_cd_label: Label
var _auto_btn: Button
var _cam_btn: Button

var _modal_backdrop: ColorRect
var _modal_title: Label
var _modal_content: VBoxContainer
var _active_modal: String = ""

var _equipped_text: String = "Nenhuma"
var _stashed_text: String = "Vazia"
var _min_sell_level: int = 2
var _sell_price: int = 15
var _market_items: Array[Dictionary] = []
var _current_class: String = "APRENDIZ"
var _last_prog: Dictionary = {}

var _skill_cooldowns: Dictionary = {}
var _skill_max_cds: Dictionary = {0: 0.7, 1: 4.0, 2: 5.5, 3: 7.0, 4: 9.0, 5: 12.0}
var _heal_cd: float = 0.0


func _ready() -> void:
	layer = 10
	_build_hud_layout()
	_build_modal_window()
	_build_login_overlay()


func is_chat_focused() -> bool:
	return _chat_input != null and _chat_input.has_focus()


func is_modal_open() -> bool:
	return not _active_modal.is_empty() or _login_overlay.visible


func focus_chat() -> void:
	if _login_overlay.visible:
		return
	_chat_input.grab_focus()


func close_modal() -> void:
	_active_modal = ""
	_modal_backdrop.visible = false


func toggle_modal(modal_name: String) -> void:
	if _login_overlay.visible:
		return
	if _active_modal == modal_name:
		close_modal()
		return
	_active_modal = modal_name
	_modal_backdrop.visible = true
	if modal_name == "FORGE":
		slash_command_requested.emit("/status")
	elif modal_name == "MARKET":
		slash_command_requested.emit("/mercado")
	elif modal_name == "CLASSES":
		slash_command_requested.emit("/classe")
	_refresh_modal_contents()


func hide_login() -> void:
	_login_overlay.visible = false


func set_login_status(msg: String) -> void:
	_login_status.text = msg


func update_character_card(player_name: String, connected: bool, cur_hp: int, max_hp: int, prog: Dictionary) -> void:
	_last_prog = prog
	var lv: int = prog.get("combat_level", 1)
	var min_lv: int = prog.get("mining_level", 1)
	var ore: int = prog.get("ore_balance", 0)
	var refine: int = prog.get("weapon_refine", 0)
	var atk: int = prog.get("total_atk", 25)
	var skills: Array = prog.get("skills", [0])

	_name_lbl.text = "%s  Nv.%d" % [player_name, lv] if connected else "%s (OFFLINE)" % player_name
	var cp := (lv * 90) + (min_lv * 45) + (refine * 140) + (atk * 14) + (skills.size() * 165) + int(max_hp / 2)
	if _current_class.contains("LENDARIO"):
		cp += 650
	elif _current_class != "APRENDIZ":
		cp += 200
	_cp_lbl.text = "CP %d" % cp
	_class_lbl.text = "CLASSE: %s" % _current_class

	_hp_bar.max_value = maxf(1.0, float(max_hp))
	_hp_bar.value = clampf(float(cur_hp), 0.0, float(max_hp))
	_hp_text.text = "HP  %d / %d" % [cur_hp, max_hp]
	_stats_lbl.text = "Arma +%d  |  ATK %d  |  Aco Sombrio: %d  |  Miner. Nv.%d" % [refine, atk, ore, min_lv]

	# Atualiza slots de skills desbloqueadas
	for i in range(6):
		var unlocked := (i == 0) or (i < skills.size())
		_skill_lock_labels[i].visible = not unlocked

	_update_quest_tracker(lv, min_lv, ore, refine, skills.size())


func update_coords(pos: Vector3) -> void:
	_coords_lbl.text = "REINO MEDIEVAL   (%d, %d)" % [int(round(pos.x)), int(round(pos.z))]


func update_target_frame(target: EntityVisual) -> void:
	if target == null or not target.has_vitals:
		_target_panel.visible = false
		return
	_target_panel.visible = true
	var prefix := "[WORLD BOSS] " if target.is_boss else ""
	_target_name_lbl.text = prefix + target.display_name.to_upper()
	_target_hp_bar.max_value = maxf(1.0, float(target.max_hp))
	_target_hp_bar.value = clampf(float(target.current_hp), 0.0, float(target.max_hp))
	_target_hp_lbl.text = "%d / %d" % [target.current_hp, target.max_hp]


func update_interact_prompt(text: String) -> void:
	if text.is_empty():
		_interact_banner.visible = false
	else:
		_interact_lbl.text = text
		_interact_banner.visible = true


func update_auto_and_cam(auto_on: bool, cam_label: String) -> void:
	_auto_btn.text = "AUTO [B]\nATIVO" if auto_on else "AUTO [B]\nOFF"
	_auto_btn.modulate = Color(0.55, 1.0, 0.65) if auto_on else Color(0.85, 0.88, 0.94)
	_cam_btn.text = "CAM [V]\n" + cam_label


func trigger_skill_cd(skill_id: int) -> void:
	_skill_cooldowns[skill_id] = _skill_max_cds.get(skill_id, 1.0)


func trigger_heal_cd() -> void:
	_heal_cd = 8.0


func push_chat_or_system(sender: String, message: String) -> void:
	if message.begins_with("[MERCADO_SYNC]"):
		_market_items.clear()
		var idx := message.find("MinVendaNv:")
		if idx >= 0:
			_min_sell_level = int(message.substr(idx + 11).strip_edges())
		if _active_modal == "MARKET":
			_refresh_modal_contents()
		return

	if message.begins_with("[MOCHILA]"):
		_parse_backpack(message)
		if _active_modal == "FORGE":
			_refresh_modal_contents()
		return

	if message.begins_with("[MERCADO] #"):
		_parse_market_item(message)
		if _active_modal == "MARKET":
			_refresh_modal_contents()
		return

	_parse_class_from_message(message)

	if message.contains("[DESPERTAR") or message.contains("[WORLD BOSS]"):
		_awaken_lbl.text = message
		_awaken_banner.visible = true
		_awaken_timer = 4.2
	elif message.contains("[CURA]"):
		trigger_heal_cd()

	var color_hex := "#E6EDF7"
	if message.contains("[DESPERTAR") or message.contains("[WORLD BOSS]"):
		color_hex = "#FFD447"
	elif message.contains("[FORJA]") or message.contains("[FERREIRO]") or message.contains("[MERCADO]"):
		color_hex = "#6EE7D8"
	elif message.contains("[MINERACAO]"):
		color_hex = "#9DB4FF"
	elif sender == "Combate":
		color_hex = "#FF9E8A"
	elif sender == "Sistema":
		color_hex = "#DDE8B4"

	var line := message if sender == "Sistema" or sender == "Combate" else ("%s: %s" % [sender, message])
	_chat_log.append_text("[color=%s]%s[/color]\n" % [color_hex, line])


func _process(delta: float) -> void:
	if _awaken_timer > 0.0:
		_awaken_timer -= delta
		if _awaken_timer <= 0.0:
			_awaken_banner.visible = false

	if _heal_cd > 0.0:
		_heal_cd = maxf(0.0, _heal_cd - delta)
		_heal_cd_overlay.visible = _heal_cd > 0.01
		_heal_cd_label.text = "%.1fs" % _heal_cd if _heal_cd > 0.01 else ""
	else:
		_heal_cd_overlay.visible = false
		_heal_cd_label.text = ""

	for i in range(6):
		var rem: float = _skill_cooldowns.get(i, 0.0)
		if rem > 0.0:
			rem = maxf(0.0, rem - delta)
			_skill_cooldowns[i] = rem
			_skill_cd_overlays[i].visible = rem > 0.01
			_skill_cd_labels[i].text = "%.1fs" % rem if rem > 0.01 else ""
		else:
			_skill_cd_overlays[i].visible = false
			_skill_cd_labels[i].text = ""


# =============================================================================
# Construcao da Interface Grafica (StyleBoxFlat Dark-Gold + Icones Pintados)
# =============================================================================

func _make_box(bg: Color = COL_BG, border: Color = COL_GOLD, bw: int = 2, radius: int = 6) -> StyleBoxFlat:
	var sb := StyleBoxFlat.new()
	sb.bg_color = bg
	sb.border_color = border
	sb.set_border_width_all(bw)
	sb.set_corner_radius_all(radius)
	sb.content_margin_left = 10
	sb.content_margin_right = 10
	sb.content_margin_top = 8
	sb.content_margin_bottom = 8
	return sb


func _build_hud_layout() -> void:
	var root := Control.new()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	root.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(root)

	# 1. CARD DO PERSONAGEM (Canto Superior Esquerdo - Retrato + HP + CP + Botoes Rapidos)
	var top_left := VBoxContainer.new()
	top_left.position = Vector2(18, 18)
	top_left.add_theme_constant_override("separation", 6)
	root.add_child(top_left)

	var card := PanelContainer.new()
	card.custom_minimum_size = Vector2(360, 122)
	card.add_theme_stylebox_override("panel", _make_box())
	top_left.add_child(card)

	var card_h := HBoxContainer.new()
	card_h.add_theme_constant_override("separation", 12)
	card.add_child(card_h)

	var portrait_frame := PanelContainer.new()
	portrait_frame.custom_minimum_size = Vector2(92, 92)
	portrait_frame.add_theme_stylebox_override("panel", _make_box(Color(0.03, 0.03, 0.05), COL_GOLD, 2, 4))
	var portrait := TextureRect.new()
	portrait.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	portrait.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_COVERED
	portrait.custom_minimum_size = Vector2(84, 84)
	if ResourceLoader.exists("res://assets/icons/portrait_hero.png"):
		portrait.texture = load("res://assets/icons/portrait_hero.png")
	portrait_frame.add_child(portrait)
	card_h.add_child(portrait_frame)

	var info_v := VBoxContainer.new()
	info_v.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	info_v.add_theme_constant_override("separation", 4)
	card_h.add_child(info_v)

	var head_h := HBoxContainer.new()
	info_v.add_child(head_h)
	_name_lbl = Label.new()
	_name_lbl.text = "Heroi  Nv.1"
	_name_lbl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_name_lbl.add_theme_font_size_override("font_size", 17)
	_name_lbl.add_theme_color_override("font_color", COL_GOLD_TEXT)
	head_h.add_child(_name_lbl)

	_cp_lbl = Label.new()
	_cp_lbl.text = "CP 650"
	_cp_lbl.add_theme_font_size_override("font_size", 15)
	_cp_lbl.add_theme_color_override("font_color", Color(1.0, 0.80, 0.24))
	head_h.add_child(_cp_lbl)

	_class_lbl = Label.new()
	_class_lbl.text = "CLASSE: APRENDIZ"
	_class_lbl.add_theme_font_size_override("font_size", 13)
	_class_lbl.add_theme_color_override("font_color", Color(0.68, 0.88, 1.0))
	info_v.add_child(_class_lbl)

	var hp_wrap := Control.new()
	hp_wrap.custom_minimum_size = Vector2(0, 22)
	info_v.add_child(hp_wrap)
	_hp_bar = ProgressBar.new()
	_hp_bar.set_anchors_preset(Control.PRESET_FULL_RECT)
	_hp_bar.show_percentage = false
	_hp_bar.add_theme_stylebox_override("background", _make_box(Color(0.14, 0.08, 0.08), Color(0.45, 0.36, 0.18), 1, 3))
	_hp_bar.add_theme_stylebox_override("fill", _make_box(Color(0.76, 0.14, 0.16), Color(1.0, 0.35, 0.32), 0, 3))
	_hp_bar.max_value = 200.0
	_hp_bar.value = 200.0
	hp_wrap.add_child(_hp_bar)
	_hp_text = Label.new()
	_hp_text.set_anchors_preset(Control.PRESET_FULL_RECT)
	_hp_text.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_hp_text.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_hp_text.text = "HP  200 / 200"
	_hp_text.add_theme_font_size_override("font_size", 13)
	hp_wrap.add_child(_hp_text)

	_stats_lbl = Label.new()
	_stats_lbl.text = "Arma +0  |  ATK 25  |  Aco Sombrio: 0"
	_stats_lbl.add_theme_font_size_override("font_size", 12)
	_stats_lbl.add_theme_color_override("font_color", Color(0.84, 0.88, 0.95))
	info_v.add_child(_stats_lbl)

	# Botoes rapidos [C] AVATAR | [I] FORJA | [M] MERCADO
	var quick_h := HBoxContainer.new()
	quick_h.add_theme_constant_override("separation", 6)
	top_left.add_child(quick_h)
	for item in [["[C] AVATAR", "CLASSES"], ["[I] FORJA", "FORGE"], ["[M] MERCADO", "MARKET"]]:
		var b := _make_styled_button(item[0], Vector2(116, 30))
		var m_key: String = item[1]
		b.pressed.connect(func(): toggle_modal(m_key))
		quick_h.add_child(b)

	# 2. TARGET FRAME & BANNERS (Topo Centro - estilo Lineage 2)
	var top_center := VBoxContainer.new()
	top_center.set_anchors_preset(Control.PRESET_CENTER_TOP)
	top_center.offset_left = -210
	top_center.offset_right = 210
	top_center.offset_top = 16
	top_center.add_theme_constant_override("separation", 8)
	top_center.mouse_filter = Control.MOUSE_FILTER_IGNORE
	root.add_child(top_center)

	_awaken_banner = PanelContainer.new()
	_awaken_banner.visible = false
	_awaken_banner.add_theme_stylebox_override("panel", _make_box(Color(0.20, 0.09, 0.28, 0.95), Color(1.0, 0.82, 0.22), 2, 6))
	_awaken_lbl = Label.new()
	_awaken_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_awaken_lbl.add_theme_font_size_override("font_size", 15)
	_awaken_lbl.add_theme_color_override("font_color", COL_GOLD_TEXT)
	_awaken_banner.add_child(_awaken_lbl)
	top_center.add_child(_awaken_banner)

	_target_panel = PanelContainer.new()
	_target_panel.visible = false
	_target_panel.add_theme_stylebox_override("panel", _make_box(Color(0.11, 0.04, 0.06, 0.92), Color(0.92, 0.30, 0.24), 2, 6))
	var tv := VBoxContainer.new()
	_target_panel.add_child(tv)
	_target_name_lbl = Label.new()
	_target_name_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_target_name_lbl.add_theme_font_size_override("font_size", 15)
	_target_name_lbl.add_theme_color_override("font_color", COL_GOLD_TEXT)
	tv.add_child(_target_name_lbl)
	var thp_w := Control.new()
	thp_w.custom_minimum_size = Vector2(360, 20)
	tv.add_child(thp_w)
	_target_hp_bar = ProgressBar.new()
	_target_hp_bar.set_anchors_preset(Control.PRESET_FULL_RECT)
	_target_hp_bar.show_percentage = false
	_target_hp_bar.add_theme_stylebox_override("background", _make_box(Color(0.14, 0.06, 0.07), Color(0.5, 0.2, 0.2), 1, 3))
	_target_hp_bar.add_theme_stylebox_override("fill", _make_box(Color(0.88, 0.16, 0.18), Color(1.0, 0.3, 0.3), 0, 3))
	thp_w.add_child(_target_hp_bar)
	_target_hp_lbl = Label.new()
	_target_hp_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	_target_hp_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_target_hp_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_target_hp_lbl.add_theme_font_size_override("font_size", 12)
	thp_w.add_child(_target_hp_lbl)
	top_center.add_child(_target_panel)

	_interact_banner = PanelContainer.new()
	_interact_banner.visible = false
	_interact_banner.add_theme_stylebox_override("panel", _make_box(Color(0.14, 0.10, 0.04, 0.94), COL_GOLD, 2, 6))
	_interact_lbl = Label.new()
	_interact_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_interact_lbl.add_theme_font_size_override("font_size", 15)
	_interact_lbl.add_theme_color_override("font_color", COL_GOLD_TEXT)
	_interact_banner.add_child(_interact_lbl)
	top_center.add_child(_interact_banner)

	# 3. PAINEL DE REINO & MISSAO ATIVA (Canto Superior Direito)
	var top_right := VBoxContainer.new()
	top_right.set_anchors_preset(Control.PRESET_TOP_RIGHT)
	top_right.offset_left = -268
	top_right.offset_right = -18
	top_right.offset_top = 18
	top_right.add_theme_constant_override("separation", 8)
	root.add_child(top_right)

	var loc_panel := PanelContainer.new()
	loc_panel.add_theme_stylebox_override("panel", _make_box())
	_coords_lbl = Label.new()
	_coords_lbl.text = "REINO MEDIEVAL   (0, 0)"
	_coords_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_coords_lbl.add_theme_font_size_override("font_size", 13)
	_coords_lbl.add_theme_color_override("font_color", COL_GOLD_TEXT)
	loc_panel.add_child(_coords_lbl)
	top_right.add_child(loc_panel)

	var quest_panel := PanelContainer.new()
	quest_panel.add_theme_stylebox_override("panel", _make_box())
	var qv := VBoxContainer.new()
	quest_panel.add_child(qv)
	_quest_title_lbl = Label.new()
	_quest_title_lbl.text = "[MISSAO] 1. DESPERTAR DE AVATAR"
	_quest_title_lbl.add_theme_font_size_override("font_size", 13)
	_quest_title_lbl.add_theme_color_override("font_color", Color(1.0, 0.84, 0.30))
	qv.add_child(_quest_title_lbl)
	_quest_body_lbl = Label.new()
	_quest_body_lbl.text = "Abra [C] AVATAR e escolha sua classe!"
	_quest_body_lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_quest_body_lbl.add_theme_font_size_override("font_size", 12)
	qv.add_child(_quest_body_lbl)
	top_right.add_child(quest_panel)

	var help_panel := PanelContainer.new()
	help_panel.add_theme_stylebox_override("panel", _make_box(Color(0.04, 0.05, 0.08, 0.78), Color(0.45, 0.48, 0.56, 0.7), 1, 5))
	var hl := Label.new()
	hl.text = "Clique Esq: Mover / Alvo\nWASD: Mover | 1-6: Skills\nQ: Pocao | E: Minerar/Bau\nBotao Dir + Scroll: Camera"
	hl.add_theme_font_size_override("font_size", 12)
	hl.add_theme_color_override("font_color", Color(0.80, 0.84, 0.92))
	help_panel.add_child(hl)
	top_right.add_child(help_panel)

	# 4. CHAT & LOG DE COMBATE (Canto Inferior Esquerdo)
	var chat_box := PanelContainer.new()
	chat_box.set_anchors_preset(Control.PRESET_BOTTOM_LEFT)
	chat_box.offset_left = 18
	chat_box.offset_right = 418
	chat_box.offset_top = -205
	chat_box.offset_bottom = -18
	chat_box.add_theme_stylebox_override("panel", _make_box(Color(0.04, 0.05, 0.08, 0.82), Color(0.55, 0.46, 0.24, 0.85), 1, 6))
	root.add_child(chat_box)

	var cv := VBoxContainer.new()
	cv.add_theme_constant_override("separation", 6)
	chat_box.add_child(cv)
	_chat_log = RichTextLabel.new()
	_chat_log.bbcode_enabled = true
	_chat_log.scroll_following = true
	_chat_log.size_flags_vertical = Control.SIZE_EXPAND_FILL
	_chat_log.add_theme_font_size_override("normal_font_size", 13)
	cv.add_child(_chat_log)

	_chat_input = LineEdit.new()
	_chat_input.placeholder_text = "[Enter] Chat ou comandos (/classe /forjar /mercado)"
	_chat_input.add_theme_font_size_override("font_size", 13)
	_chat_input.text_submitted.connect(func(txt: String):
		var clean := txt.strip_edges()
		if not clean.is_empty():
			slash_command_requested.emit(clean)
		_chat_input.clear()
		_chat_input.release_focus()
	)
	cv.add_child(_chat_input)

	# 5. HOTBAR CLASSICA DE MMORPG (Centro Inferior - Icones Pintados Reais!)
	var bar_panel := PanelContainer.new()
	bar_panel.set_anchors_preset(Control.PRESET_CENTER_BOTTOM)
	bar_panel.offset_left = -332
	bar_panel.offset_right = 332
	bar_panel.offset_top = -94
	bar_panel.offset_bottom = -16
	bar_panel.add_theme_stylebox_override("panel", _make_box(Color(0.04, 0.045, 0.075, 0.92), COL_GOLD, 2, 8))
	root.add_child(bar_panel)

	var bar_h := HBoxContainer.new()
	bar_h.add_theme_constant_override("separation", 6)
	bar_h.alignment = BoxContainer.ALIGNMENT_CENTER
	bar_panel.add_child(bar_h)

	# Slot [Q] Pocao de Vida
	var heal_slot := _create_icon_slot("Q", "res://assets/icons/potion_hp.png", Color(0.86, 0.24, 0.26))
	heal_slot["btn"].pressed.connect(func(): heal_clicked.emit())
	_heal_cd_overlay = heal_slot["cd_bg"]
	_heal_cd_label = heal_slot["cd_lbl"]
	bar_h.add_child(heal_slot["wrap"])

	var rarity_colors := [
		Color(0.75, 0.78, 0.84),
		Color(0.36, 0.86, 0.48),
		Color(0.32, 0.66, 1.0),
		Color(0.76, 0.44, 1.0),
		Color(1.0, 0.56, 0.18),
		Color(1.0, 0.84, 0.22),
	]
	for i in range(6):
		var slot := _create_icon_slot(str(i + 1), "res://assets/icons/skill_%d.png" % i, rarity_colors[i])
		var idx := i
		slot["btn"].pressed.connect(func(): skill_slot_clicked.emit(idx))
		_skill_buttons.append(slot["btn"])
		_skill_cd_overlays.append(slot["cd_bg"])
		_skill_cd_labels.append(slot["cd_lbl"])
		_skill_lock_labels.append(slot["lock_lbl"])
		bar_h.add_child(slot["wrap"])

	_auto_btn = _make_styled_button("AUTO [B]\nOFF", Vector2(78, 60))
	_auto_btn.pressed.connect(func(): auto_combat_clicked.emit())
	bar_h.add_child(_auto_btn)

	_cam_btn = _make_styled_button("CAM [V]\nLINEAGE 3D", Vector2(88, 60))
	_cam_btn.pressed.connect(func(): camera_cycle_clicked.emit())
	bar_h.add_child(_cam_btn)


func _create_icon_slot(hotkey: String, icon_path: String, border_col: Color) -> Dictionary:
	var wrap := Control.new()
	wrap.custom_minimum_size = Vector2(60, 60)

	var btn := Button.new()
	btn.set_anchors_preset(Control.PRESET_FULL_RECT)
	btn.add_theme_stylebox_override("normal", _make_box(Color(0.06, 0.06, 0.09), border_col, 2, 5))
	btn.add_theme_stylebox_override("hover", _make_box(Color(0.12, 0.12, 0.18), Color(1.0, 0.90, 0.45), 2, 5))
	btn.add_theme_stylebox_override("pressed", _make_box(Color(0.18, 0.14, 0.08), Color(1.0, 0.85, 0.25), 2, 5))
	wrap.add_child(btn)

	var icon := TextureRect.new()
	icon.set_anchors_preset(Control.PRESET_FULL_RECT)
	icon.offset_left = 3; icon.offset_top = 3; icon.offset_right = -3; icon.offset_bottom = -3
	icon.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	icon.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_COVERED
	icon.mouse_filter = Control.MOUSE_FILTER_IGNORE
	if ResourceLoader.exists(icon_path):
		icon.texture = load(icon_path)
	wrap.add_child(icon)

	var hk := Label.new()
	hk.text = hotkey
	hk.position = Vector2(5, 2)
	hk.add_theme_font_size_override("font_size", 12)
	hk.add_theme_color_override("font_color", COL_GOLD_TEXT)
	hk.add_theme_color_override("font_outline_color", Color.BLACK)
	hk.add_theme_constant_override("outline_size", 4)
	wrap.add_child(hk)

	var lock_lbl := Label.new()
	lock_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	lock_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	lock_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	lock_lbl.text = "LOCK"
	lock_lbl.visible = false
	lock_lbl.add_theme_font_size_override("font_size", 11)
	lock_lbl.add_theme_color_override("font_color", Color(0.85, 0.85, 0.90, 0.85))
	lock_lbl.add_theme_color_override("font_outline_color", Color.BLACK)
	lock_lbl.add_theme_constant_override("outline_size", 5)
	wrap.add_child(lock_lbl)

	var cd_bg := ColorRect.new()
	cd_bg.set_anchors_preset(Control.PRESET_FULL_RECT)
	cd_bg.color = Color(0.02, 0.02, 0.05, 0.72)
	cd_bg.visible = false
	cd_bg.mouse_filter = Control.MOUSE_FILTER_IGNORE
	wrap.add_child(cd_bg)

	var cd_lbl := Label.new()
	cd_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	cd_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	cd_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	cd_lbl.add_theme_font_size_override("font_size", 14)
	cd_lbl.add_theme_color_override("font_color", COL_GOLD_TEXT)
	cd_lbl.mouse_filter = Control.MOUSE_FILTER_IGNORE
	wrap.add_child(cd_lbl)

	return {"wrap": wrap, "btn": btn, "cd_bg": cd_bg, "cd_lbl": cd_lbl, "lock_lbl": lock_lbl}


func _make_styled_button(label_text: String, min_size: Vector2) -> Button:
	var b := Button.new()
	b.text = label_text
	b.custom_minimum_size = min_size
	b.add_theme_font_size_override("font_size", 12)
	b.add_theme_color_override("font_color", COL_TEXT)
	b.add_theme_stylebox_override("normal", _make_box(Color(0.09, 0.10, 0.15, 0.95), Color(0.72, 0.58, 0.25), 1, 5))
	b.add_theme_stylebox_override("hover", _make_box(Color(0.18, 0.15, 0.09, 0.98), Color(1.0, 0.84, 0.30), 2, 5))
	b.add_theme_stylebox_override("pressed", _make_box(Color(0.24, 0.19, 0.09, 1.0), Color(1.0, 0.90, 0.42), 2, 5))
	return b


# =============================================================================
# Modais Clicaveis Dark-Gold ([C] Classes, [I] Forja & Mochila, [M] Mercado)
# =============================================================================

func _build_modal_window() -> void:
	_modal_backdrop = ColorRect.new()
	_modal_backdrop.set_anchors_preset(Control.PRESET_FULL_RECT)
	_modal_backdrop.color = Color(0.01, 0.01, 0.03, 0.62)
	_modal_backdrop.visible = false
	add_child(_modal_backdrop)

	var center := CenterContainer.new()
	center.set_anchors_preset(Control.PRESET_FULL_RECT)
	_modal_backdrop.add_child(center)

	var panel := PanelContainer.new()
	panel.custom_minimum_size = Vector2(620, 440)
	panel.add_theme_stylebox_override("panel", _make_box(COL_BG, COL_GOLD, 2, 8))
	center.add_child(panel)

	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 10)
	panel.add_child(v)

	var header := HBoxContainer.new()
	v.add_child(header)
	_modal_title = Label.new()
	_modal_title.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_modal_title.add_theme_font_size_override("font_size", 18)
	_modal_title.add_theme_color_override("font_color", COL_GOLD_TEXT)
	header.add_child(_modal_title)

	var close_btn := _make_styled_button("X", Vector2(34, 30))
	close_btn.pressed.connect(close_modal)
	header.add_child(close_btn)

	_modal_content = VBoxContainer.new()
	_modal_content.size_flags_vertical = Control.SIZE_EXPAND_FILL
	_modal_content.add_theme_constant_override("separation", 8)
	v.add_child(_modal_content)


func _refresh_modal_contents() -> void:
	for ch in _modal_content.get_children():
		ch.queue_free()

	if _active_modal == "CLASSES":
		_modal_title.text = "AVATARES & CLASSES EVOLUIVEIS   (ATUAL: %s)" % _current_class
		var rows := [
			["GUERREIRO [Cavaleiro de Aco]", "+20% Dano Fisico | +30 HP Max | Livre", "/classe guerreiro"],
			["ARCANISTA [Mago de Batalha]", "+28% Dano Total | +15 HP Max | Combate Nv.2 ou 1 Skill", "/classe arcanista"],
			["MINERADOR [Explorador]", "+2 Aco Sombrio extra/coleta | +10 HP | Livre", "/classe minerador"],
			["FERREIRO [Mestre da Bigorna]", "+15% Refino | Libera Forja de Armas UUID | Miner. Nv.2 ou 6 Aco", "/classe ferreiro"],
			["FERREIRO LENDARIO [Secreta]", "+25% Dano | +50 HP | Armadura Dourada | Arma +5 ou Skill Mitica", "/classe lendario"],
		]
		for r in rows:
			var card := PanelContainer.new()
			card.add_theme_stylebox_override("panel", _make_box(Color(0.08, 0.09, 0.14), Color(0.55, 0.46, 0.25), 1, 5))
			var h := HBoxContainer.new()
			card.add_child(h)
			var txt_v := VBoxContainer.new()
			txt_v.size_flags_horizontal = Control.SIZE_EXPAND_FILL
			var t1 := Label.new(); t1.text = r[0]; t1.add_theme_color_override("font_color", COL_GOLD_TEXT)
			var t2 := Label.new(); t2.text = r[1]; t2.add_theme_font_size_override("font_size", 12)
			txt_v.add_child(t1); txt_v.add_child(t2)
			h.add_child(txt_v)
			var btn := _make_styled_button("ESCOLHER", Vector2(118, 36))
			var cmd: String = r[2]
			btn.pressed.connect(func(): slash_command_requested.emit(cmd))
			h.add_child(btn)
			_modal_content.add_child(card)

	elif _active_modal == "FORGE":
		_modal_title.text = "FORJA & MOCHILA   (ACO SOMBRIO: %d)" % _last_prog.get("ore_balance", 0)
		var info := PanelContainer.new()
		info.add_theme_stylebox_override("panel", _make_box(Color(0.08, 0.09, 0.14), Color(0.55, 0.46, 0.25), 1, 5))
		var iv := VBoxContainer.new()
		var l1 := Label.new(); l1.text = "ARMA EQUIPADA: " + _equipped_text; l1.add_theme_color_override("font_color", COL_GOLD_TEXT)
		var l2 := Label.new(); l2.text = "MOCHILA: " + _stashed_text; l2.add_theme_color_override("font_color", Color(0.68, 0.94, 1.0))
		iv.add_child(l1); iv.add_child(l2)
		info.add_child(iv)
		_modal_content.add_child(info)

		var act_h := HBoxContainer.new()
		act_h.add_theme_constant_override("separation", 10)
		var b_forge := _make_styled_button("FORJAR ARMA (8 ACO)", Vector2(280, 44))
		b_forge.pressed.connect(func(): slash_command_requested.emit("/forjar"))
		var b_equip := _make_styled_button("EQUIPAR DA MOCHILA", Vector2(280, 44))
		b_equip.pressed.connect(func(): slash_command_requested.emit("/equipar"))
		act_h.add_child(b_forge); act_h.add_child(b_equip)
		_modal_content.add_child(act_h)

		var eff_lv := maxi(_last_prog.get("combat_level", 1), _last_prog.get("mining_level", 1))
		var gate_lbl := Label.new()
		gate_lbl.text = "VENDA NO MERCADO: LIBERADA (Nv.%d)" % eff_lv if eff_lv >= _min_sell_level else "VENDA BLOQUEADA: EXIGE NV.%d (COMBATE OU MINERACAO)" % _min_sell_level
		gate_lbl.add_theme_color_override("font_color", Color(0.42, 0.96, 0.56) if eff_lv >= _min_sell_level else Color(0.98, 0.44, 0.40))
		_modal_content.add_child(gate_lbl)

		var sell_h := HBoxContainer.new()
		sell_h.add_theme_constant_override("separation", 8)
		var b_minus := _make_styled_button("-5", Vector2(54, 40))
		b_minus.pressed.connect(func(): _sell_price = maxi(5, _sell_price - 5); _refresh_modal_contents())
		var p_lbl := Label.new(); p_lbl.text = " %d ACO " % _sell_price; p_lbl.add_theme_color_override("font_color", COL_GOLD_TEXT)
		var b_plus := _make_styled_button("+5", Vector2(54, 40))
		b_plus.pressed.connect(func(): _sell_price = mini(500, _sell_price + 5); _refresh_modal_contents())
		var b_sell := _make_styled_button("ANUNCIAR POR %d ACO" % _sell_price, Vector2(320, 40))
		b_sell.pressed.connect(func(): slash_command_requested.emit("/vender %d" % _sell_price))
		sell_h.add_child(b_minus); sell_h.add_child(p_lbl); sell_h.add_child(b_plus); sell_h.add_child(b_sell)
		_modal_content.add_child(sell_h)

	elif _active_modal == "MARKET":
		_modal_title.text = "MERCADO GLOBAL DE ACO SOMBRIO   (SALDO: %d)" % _last_prog.get("ore_balance", 0)
		var ref_btn := _make_styled_button("ATUALIZAR ANUNCIOS", Vector2(200, 32))
		ref_btn.pressed.connect(func(): slash_command_requested.emit("/mercado"))
		_modal_content.add_child(ref_btn)

		if _market_items.is_empty():
			var empty := Label.new()
			empty.text = "Nenhum item listado no momento.\nJogadores Nv.%d+ podem anunciar armas em [I] FORJA." % _min_sell_level
			_modal_content.add_child(empty)
		else:
			for it in _market_items:
				var row := PanelContainer.new()
				row.add_theme_stylebox_override("panel", _make_box(Color(0.08, 0.09, 0.14), Color(0.55, 0.46, 0.25), 1, 5))
				var h := HBoxContainer.new()
				row.add_child(h)
				var lbl := Label.new()
				lbl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
				lbl.text = "#%d [%s] %s (+%d ATK)  |  %d Aco  |  Vend: %s" % [it["id"], it["rarity"], it["name"], it["atk"], it["price"], it["seller"]]
				lbl.add_theme_color_override("font_color", COL_GOLD_TEXT)
				h.add_child(lbl)
				var buy := _make_styled_button("COMPRAR", Vector2(110, 34))
				var lid: int = it["id"]
				buy.pressed.connect(func(): slash_command_requested.emit("/comprar %d" % lid))
				h.add_child(buy)
				_modal_content.add_child(row)


# =============================================================================
# Tela Inicial de Conexao ao Servidor Java (127.0.0.1:7777)
# =============================================================================

func _build_login_overlay() -> void:
	_login_overlay = ColorRect.new()
	_login_overlay.set_anchors_preset(Control.PRESET_FULL_RECT)
	_login_overlay.color = Color(0.02, 0.025, 0.045, 0.78)
	add_child(_login_overlay)

	var center := CenterContainer.new()
	center.set_anchors_preset(Control.PRESET_FULL_RECT)
	_login_overlay.add_child(center)

	var panel := PanelContainer.new()
	panel.custom_minimum_size = Vector2(440, 320)
	panel.add_theme_stylebox_override("panel", _make_box(COL_BG, COL_GOLD, 2, 10))
	center.add_child(panel)

	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 12)
	panel.add_child(v)

	var title := Label.new()
	title.text = "CHRONICLES OF DARKSTEEL"
	title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	title.add_theme_font_size_override("font_size", 24)
	title.add_theme_color_override("font_color", COL_GOLD_TEXT)
	v.add_child(title)

	var sub := Label.new()
	sub.text = "MMORPG 3D — Base Godot 4 + Servidor Java 21"
	sub.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	sub.add_theme_font_size_override("font_size", 13)
	sub.add_theme_color_override("font_color", Color(0.75, 0.80, 0.90))
	v.add_child(sub)

	_name_edit = LineEdit.new()
	_name_edit.text = "Heroi"
	_name_edit.placeholder_text = "Nome do Personagem"
	v.add_child(_name_edit)

	_host_edit = LineEdit.new()
	_host_edit.text = "127.0.0.1:7777"
	_host_edit.placeholder_text = "Servidor (ex: 127.0.0.1:7777)"
	v.add_child(_host_edit)

	var btn_enter := _make_styled_button("ENTRAR NO SERVIDOR", Vector2(0, 44))
	btn_enter.pressed.connect(func():
		var parts := _host_edit.text.strip_edges().split(":")
		var h := parts[0] if parts.size() >= 1 and not parts[0].is_empty() else "127.0.0.1"
		var p := int(parts[1]) if parts.size() >= 2 else 7777
		_login_status.text = "Conectando em %s:%d..." % [h, p]
		login_requested.emit(h, p, _name_edit.text.strip_edges())
	)
	v.add_child(btn_enter)

	var btn_off := _make_styled_button("EXPLORAR MAPA OFFLINE (PREVIEW)", Vector2(0, 36))
	btn_off.pressed.connect(func():
		hide_login()
		offline_requested.emit(_name_edit.text.strip_edges())
	)
	v.add_child(btn_off)

	_login_status = Label.new()
	_login_status.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_login_status.add_theme_font_size_override("font_size", 12)
	_login_status.add_theme_color_override("font_color", Color(0.95, 0.78, 0.42))
	_login_status.text = "Inicie .\\gradlew.bat :mmo-server:run para multiplayer"
	v.add_child(_login_status)


func _update_quest_tracker(lv: int, min_lv: int, ore: int, refine: int, skills_count: int) -> void:
	if _current_class == "APRENDIZ":
		_quest_title_lbl.text = "[MISSAO] 1. DESPERTAR DE AVATAR"
		_quest_body_lbl.text = "Abra [C] AVATAR e escolha sua classe!"
	elif ore < 3 and min_lv < 2:
		_quest_title_lbl.text = "[MISSAO] 2. ACO SOMBRIO"
		_quest_body_lbl.text = "Va a Mina (Oeste) e minere Aco Sombrio [E]."
	elif refine < 1:
		_quest_title_lbl.text = "[MISSAO] 3. TEMPERA NA FORJA"
		_quest_body_lbl.text = "Refine sua arma +1 no Mestre Ferreiro [E]."
	elif lv < 2:
		_quest_title_lbl.text = "[MISSAO] 4. CACA AOS GOBLINS"
		_quest_body_lbl.text = "Derrote Goblins a Leste para Nv.2 (libera Mercado)."
	elif skills_count <= 1:
		_quest_title_lbl.text = "[MISSAO] 5. O REI GOBLIN"
		_quest_body_lbl.text = "Derrote o Rei Goblin (24,-22) e abra o Bau [E]!"
	else:
		_quest_title_lbl.text = "[MISSAO] 6. LENDA OVERGEARED"
		_quest_body_lbl.text = "Forje e negocie em [I]/[M] rumo a Arma +5!"


func _parse_class_from_message(msg: String) -> void:
	var m := "[CLASSE] Agora voce e "
	var idx := msg.find(m)
	if idx >= 0:
		var end := msg.find("!", idx + m.length())
		if end > idx:
			_current_class = msg.substr(idx + m.length(), end - (idx + m.length())).to_upper()
			return
	var c := "[CLASSE] Atual: "
	var ci := msg.find(c)
	if ci >= 0:
		var end2 := msg.find(" |", ci + c.length())
		if end2 > ci:
			_current_class = msg.substr(ci + c.length(), end2 - (ci + c.length())).to_upper()


func _parse_backpack(msg: String) -> void:
	var eq_i := msg.find("Equip:")
	var mo_i := msg.find(" | Mochila:")
	var min_i := msg.find(" | MinVendaNv:")
	if eq_i >= 0 and mo_i > eq_i:
		_equipped_text = msg.substr(eq_i + 6, mo_i - (eq_i + 6)).strip_edges()
	if mo_i >= 0:
		_stashed_text = (msg.substr(mo_i + 11, min_i - (mo_i + 11)) if min_i > mo_i else msg.substr(mo_i + 11)).strip_edges()
	if min_i >= 0:
		_min_sell_level = int(msg.substr(min_i + 14).strip_edges())


func _parse_market_item(msg: String) -> void:
	var rx := RegEx.new()
	rx.compile("\\[MERCADO\\]\\s+#(\\d+)\\s+\\[([^\\]]+)\\]\\s+(.+?)\\s+\\(\\+(\\d+)\\s+ATK\\)\\s*\\|\\s*(\\d+)\\s+Aco\\s*\\|\\s*Vend:\\s*(.+)")
	var res := rx.search(msg)
	if res == null:
		return
	var item := {
		"id": int(res.get_string(1)),
		"rarity": res.get_string(2),
		"name": res.get_string(3),
		"atk": int(res.get_string(4)),
		"price": int(res.get_string(5)),
		"seller": res.get_string(6).strip_edges(),
	}
	_market_items = _market_items.filter(func(x): return x["id"] != item["id"])
	_market_items.append(item)
