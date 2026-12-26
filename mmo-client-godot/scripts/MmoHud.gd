class_name MmoHud
extends CanvasLayer

## HUD MMORPG AAA estilo AVATARA / LINEAGE 2 / MIR4 com molduras metalicas douradas pintadas
## (portrait_frame.png, skill_slot_frame.png, ornate_panel_9slice.png), barras polidas de HP/MP/XP,
## hotbar clicavel livre [Q] + [1..6], tracker de missao elegante e modais [C]/[I]/[M].

signal login_requested(host: String, port: int, player_name: String)
signal offline_requested(player_name: String)
signal skill_clicked(slot_index: int)
signal heal_clicked()
signal auto_toggled()
signal camera_cycle_clicked()
signal slash_command_requested(command: String)
signal chat_submitted(text: String)

const COL_GOLD := Color(0.88, 0.72, 0.34, 1.0)
const COL_GOLD_BRIGHT := Color(1.0, 0.90, 0.56, 1.0)
const COL_TEXT := Color(0.95, 0.94, 0.90, 1.0)
const COL_MUTED := Color(0.72, 0.74, 0.80, 1.0)

const SKILL_NAMES := [
	"Golpe Runico",
	"Corte Giratorio",
	"Quebra-Terra",
	"Lamina Sombria",
	"Tempestade Arcana",
	"Juizo Mitico"
]

const SKILL_COOLDOWNS := [0.45, 2.2, 3.2, 2.8, 4.0, 5.5]

var _ornate_panel_tex: Texture2D = null
var _portrait_frame_tex: Texture2D = null
var _portrait_hero_tex: Texture2D = null
var _skill_frame_tex: Texture2D = null

# Elementos do Hero Card (Top-Left)
var _hero_name_lbl: Label
var _hero_level_lbl: Label
var _hero_cp_lbl: Label
var _hero_class_lbl: Label
var _hero_hp_bar: ProgressBar
var _hero_hp_lbl: Label
var _hero_mp_bar: ProgressBar
var _hero_meta_lbl: Label

# Target Frame (Top-Center)
var _target_panel: PanelContainer
var _target_name_lbl: Label
var _target_hp_bar: ProgressBar
var _target_hp_lbl: Label

# Top-Right & Quest Tracker
var _cam_badge_lbl: Label
var _auto_btn: Button
var _quest_title_lbl: Label
var _quest_desc_lbl: Label

# Prompt de Interacao [E]
var _interact_banner: PanelContainer
var _interact_lbl: Label

# Chat (Bottom-Left)
var _chat_log: RichTextLabel
var _chat_input: LineEdit

# Hotbar (Bottom-Center) + Barra de XP inferior
var _skill_buttons: Array[Button] = []
var _skill_cd_labels: Array[Label] = []
var _skill_cd_overlays: Array[ColorRect] = []
var _skill_cds: PackedFloat32Array = PackedFloat32Array([0, 0, 0, 0, 0, 0])
var _potion_count_lbl: Label
var _xp_bar: ProgressBar
var _xp_lbl: Label

# Banner de Despertar / Eventos
var _banner_panel: PanelContainer
var _banner_lbl: Label
var _banner_timer: float = 0.0

# Modais [C]/[I]/[M]
var _modal_backdrop: ColorRect
var _modal_title_lbl: Label
var _modal_content: VBoxContainer
var _active_modal: String = ""

# Tela de Login
var _login_overlay: ColorRect
var _host_edit: LineEdit
var _name_edit: LineEdit
var _login_status_lbl: Label

# Estado em cache
var _current_class: String = "GUERREIRO"
var _equipped_text: String = "Espada Runica +0"
var _stashed_text: String = "Nenhuma"
var _min_sell_level: int = 2
var _sell_price: int = 10
var _market_items: Array[Dictionary] = []
var _last_prog: Dictionary = {
	"darksteel": 0, "combat_level": 1, "mining_level": 1, "smith_level": 1,
	"weapon_refine": 0, "attack_power": 24, "potions": 3, "skills": [0, 1, 2, 3, 4, 5]
}


func _ready() -> void:
	_load_ui_textures()
	_build_hero_frame()
	_build_target_frame()
	_build_top_right_and_quest()
	_build_interact_banner()
	_build_event_banner()
	_build_chat_panel()
	_build_hotbar_and_xp()
	_build_modal_system()
	_build_login_overlay()


func _load_ui_textures() -> void:
	if ResourceLoader.exists("res://assets/ui/ornate_panel_9slice.png"):
		_ornate_panel_tex = load("res://assets/ui/ornate_panel_9slice.png")
	if ResourceLoader.exists("res://assets/ui/portrait_frame.png"):
		_portrait_frame_tex = load("res://assets/ui/portrait_frame.png")
	if ResourceLoader.exists("res://assets/ui/portrait_hero_circle.png"):
		_portrait_hero_tex = load("res://assets/ui/portrait_hero_circle.png")
	elif ResourceLoader.exists("res://assets/icons/portrait_hero.png"):
		_portrait_hero_tex = load("res://assets/icons/portrait_hero.png")
	if ResourceLoader.exists("res://assets/ui/skill_slot_frame.png"):
		_skill_frame_tex = load("res://assets/ui/skill_slot_frame.png")


func show_login_status(msg: String) -> void:
	if _login_status_lbl != null:
		_login_status_lbl.text = msg


func hide_login_overlay() -> void:
	if _login_overlay != null:
		_login_overlay.visible = false


func is_chat_focused() -> bool:
	return _chat_input != null and _chat_input.visible and _chat_input.has_focus()


func is_modal_open() -> bool:
	return not _active_modal.is_empty()


func open_chat_input() -> void:
	_chat_input.visible = true
	_chat_input.grab_focus()


func is_skill_on_cooldown(slot_idx: int) -> bool:
	if slot_idx < 0 or slot_idx >= _skill_cds.size():
		return false
	return _skill_cds[slot_idx] > 0.05


func update_hero_state(player_name: String, hp: int, max_hp: int, prog: Dictionary, cam_label: String, auto_on: bool) -> void:
	_last_prog = prog
	var lv: int = int(prog.get("combat_level", 1))
	var min_lv: int = int(prog.get("mining_level", 1))
	var ore: int = int(prog.get("darksteel", 0))
	var refine: int = int(prog.get("weapon_refine", 0))
	var atk: int = int(prog.get("attack_power", 24))
	var pots: int = int(prog.get("potions", 3))
	var skills: Array = prog.get("skills", [0])

	var cp: int = (lv * 95) + (min_lv * 45) + (refine * 140) + (atk * 14) + (skills.size() * 165) + int(max_hp / 2)

	_hero_name_lbl.text = player_name
	_hero_level_lbl.text = str(lv)
	_hero_cp_lbl.text = "CP %d" % cp
	_hero_class_lbl.text = _current_class
	_hero_hp_bar.max_value = maxf(1.0, float(max_hp))
	_hero_hp_bar.value = float(hp)
	_hero_hp_lbl.text = "%d / %d" % [hp, max_hp]
	_hero_mp_bar.value = 100.0
	_hero_meta_lbl.text = "Aco Sombrio: %d   |   Arma +%d   |   ATK %d" % [ore, refine, atk]
	_potion_count_lbl.text = "x%d" % pots

	_cam_badge_lbl.text = cam_label
	_auto_btn.text = "[B] AUTO: ON" if auto_on else "[B] AUTO: OFF"
	_auto_btn.add_theme_color_override("font_color", Color(0.35, 1.0, 0.55) if auto_on else COL_GOLD_BRIGHT)

	# Barra de XP visual baseada na progressao atual
	var xp_pct: float = clampf(float((lv * 37 + ore * 7) % 100), 12.0, 96.0)
	_xp_bar.value = xp_pct
	_xp_lbl.text = "Nv.%d  %s   —   Maestria Combate %d  |  Mineracao %d" % [lv, _current_class, lv, min_lv]

	# Atualiza tracker de missao
	if lv < 2 and ore < 5:
		_quest_title_lbl.text = "Despertar do Aco Sombrio"
		_quest_desc_lbl.text = "Teste suas skills [1..6] e cace Goblins a Leste ou minere Aco Sombrio [E]."
	elif refine < 1:
		_quest_title_lbl.text = "A Forja da Vila"
		_quest_desc_lbl.text = "Fale com o Ferreiro [E] ou abra [I] FORJA para aprimorar sua arma."
	else:
		_quest_title_lbl.text = "Cacada ao Rei Goblin"
		_quest_desc_lbl.text = "Avance ate as Ruinas a Nordeste e derrote o World Boss pelo Bau Dourado!"


func update_target(target: EntityVisual) -> void:
	if target == null:
		_target_panel.visible = false
		return
	_target_panel.visible = true
	var prefix: String = "[WORLD BOSS] " if target.is_boss else ""
	_target_name_lbl.text = prefix + target.display_name
	_target_name_lbl.add_theme_color_override("font_color", Color(1.0, 0.45, 0.25) if target.is_boss else COL_GOLD_BRIGHT)
	_target_hp_bar.max_value = maxf(1.0, float(target.max_hp))
	_target_hp_bar.value = float(target.current_hp)
	_target_hp_lbl.text = "%d / %d" % [target.current_hp, target.max_hp]


func set_interact_prompt(text: String) -> void:
	if text.is_empty():
		_interact_banner.visible = false
	else:
		_interact_banner.visible = true
		_interact_lbl.text = text


func trigger_skill_cd(skill_id: int) -> void:
	var idx: int = clampi(skill_id, 0, 5)
	_skill_cds[idx] = SKILL_COOLDOWNS[idx]


func push_chat_or_system(sender: String, message: String) -> void:
	if message.contains("[CLASSE]"):
		_parse_class_message(message)
	if message.contains("[BOLSA]"):
		_parse_bag_message(message)
	if message.contains("[MERCADO]"):
		if message.contains("Anuncios ativos") or message.contains("vazio"):
			_market_items.clear()
		if message.contains("MinVendaNv:"):
			var idx: int = message.find("MinVendaNv:")
			_min_sell_level = int(message.substr(idx + 11, 2).strip_edges())
		_parse_market_item(message)
		if _active_modal == "MARKET":
			_rebuild_modal_body()
	if message.contains("[FORJA]") or message.contains("[EQUIPAR]") or message.contains("[BOLSA]"):
		if _active_modal == "FORGE":
			_rebuild_modal_body()

	if message.contains("DESPERTOU") or message.contains("WORLD BOSS") or message.contains("EVOLUCAO") or message.contains("LENDARI"):
		show_event_banner(message)

	var hex := "#e8e6de"
	if sender == "Sistema":
		hex = "#f5d476"
	elif sender == "Combate":
		hex = "#ff9a76"
	var line: String = message if sender == "Sistema" or sender == "Combate" else ("%s: %s" % [sender, message])
	_chat_log.append_text("[color=%s]%s[/color]\n" % [hex, line.replace("[", "[lb]")])


func show_event_banner(text: String) -> void:
	_banner_lbl.text = text
	_banner_panel.visible = true
	_banner_timer = 4.2


func toggle_modal(which: String) -> void:
	if _active_modal == which:
		close_modal()
		return
	_active_modal = which
	_modal_backdrop.visible = true
	if which == "CLASSES":
		_modal_title_lbl.text = "AVATAR & CLASSES"
		slash_command_requested.emit("/classe")
	elif which == "FORGE":
		_modal_title_lbl.text = "FORJA & INVENTARIO"
		slash_command_requested.emit("/bolsa")
	elif which == "MARKET":
		_modal_title_lbl.text = "MERCADO DE ACO SOMBRIO"
		slash_command_requested.emit("/mercado")
	_rebuild_modal_body()


func close_modal() -> void:
	_active_modal = ""
	_modal_backdrop.visible = false


func _process(delta: float) -> void:
	for i in range(6):
		if _skill_cds[i] > 0.0:
			_skill_cds[i] = maxf(0.0, _skill_cds[i] - delta)
			if _skill_cds[i] > 0.05:
				_skill_cd_overlays[i].visible = true
				_skill_cd_labels[i].text = "%.1f" % _skill_cds[i]
			else:
				_skill_cd_overlays[i].visible = false
				_skill_cd_labels[i].text = ""
	if _banner_timer > 0.0:
		_banner_timer -= delta
		if _banner_timer <= 0.0:
			_banner_panel.visible = false


# =============================================================================
# ESTILOS AAA (9-Slice Ornate Gold/Steel + Gradientes)
# =============================================================================

func _make_ornate_panel_style(pad_h: int = 12, pad_v: int = 10) -> StyleBox:
	if _ornate_panel_tex != null:
		var st := StyleBoxTexture.new()
		st.texture = _ornate_panel_tex
		st.texture_margin_left = 34.0
		st.texture_margin_top = 34.0
		st.texture_margin_right = 34.0
		st.texture_margin_bottom = 34.0
		st.content_margin_left = float(pad_h)
		st.content_margin_top = float(pad_v)
		st.content_margin_right = float(pad_h)
		st.content_margin_bottom = float(pad_v)
		return st
	return _make_flat_box(Color(0.05, 0.06, 0.10, 0.90), COL_GOLD, 2, 6)


func _make_flat_box(bg: Color, border: Color, bw: int = 1, radius: int = 4) -> StyleBoxFlat:
	var sb := StyleBoxFlat.new()
	sb.bg_color = bg
	sb.border_color = border
	sb.border_width_left = bw
	sb.border_width_top = bw
	sb.border_width_right = bw
	sb.border_width_bottom = bw
	sb.corner_radius_top_left = radius
	sb.corner_radius_top_right = radius
	sb.corner_radius_bottom_left = radius
	sb.corner_radius_bottom_right = radius
	sb.content_margin_left = 8
	sb.content_margin_right = 8
	sb.content_margin_top = 5
	sb.content_margin_bottom = 5
	return sb


func _style_shadow_label(lbl: Label, size: int, color: Color = COL_TEXT) -> void:
	lbl.add_theme_font_size_override("font_size", size)
	lbl.add_theme_color_override("font_color", color)
	lbl.add_theme_color_override("font_outline_color", Color(0.02, 0.02, 0.04, 0.95))
	lbl.add_theme_constant_override("outline_size", 3)


func _make_glossy_bar(fill_top: Color, bg_col: Color, h: float) -> ProgressBar:
	var bar := ProgressBar.new()
	bar.show_percentage = false
	bar.custom_minimum_size = Vector2(0, h)
	var bg := _make_flat_box(bg_col, Color(0.45, 0.36, 0.18, 0.9), 1, 3)
	bg.content_margin_left = 0; bg.content_margin_right = 0; bg.content_margin_top = 0; bg.content_margin_bottom = 0
	var fg := _make_flat_box(fill_top, fill_top.lightened(0.35), 1, 3)
	fg.content_margin_left = 0; fg.content_margin_right = 0; fg.content_margin_top = 0; fg.content_margin_bottom = 0
	bar.add_theme_stylebox_override("background", bg)
	bar.add_theme_stylebox_override("fill", fg)
	return bar


func _make_styled_button(txt: String, min_size: Vector2) -> Button:
	var b := Button.new()
	b.text = txt
	b.custom_minimum_size = min_size
	b.add_theme_font_size_override("font_size", 12)
	b.add_theme_color_override("font_color", COL_GOLD_BRIGHT)
	b.add_theme_color_override("font_hover_color", Color.WHITE)
	b.add_theme_color_override("font_outline_color", Color(0.02, 0.02, 0.04, 0.95))
	b.add_theme_constant_override("outline_size", 2)
	b.add_theme_stylebox_override("normal", _make_flat_box(Color(0.07, 0.08, 0.13, 0.90), Color(0.76, 0.60, 0.26, 0.95), 1, 4))
	b.add_theme_stylebox_override("hover", _make_flat_box(Color(0.18, 0.15, 0.24, 0.96), COL_GOLD_BRIGHT, 2, 4))
	b.add_theme_stylebox_override("pressed", _make_flat_box(Color(0.26, 0.20, 0.12, 0.98), COL_GOLD_BRIGHT, 2, 4))
	return b


# =============================================================================
# 1. HERO UNIT FRAME (Top-Left: Retrato Circular Dourado + Barras Polidas)
# =============================================================================

func _build_hero_frame() -> void:
	var holder := Control.new()
	holder.position = Vector2(14, 12)
	holder.custom_minimum_size = Vector2(400, 108)
	add_child(holder)

	# Painel de status atras do retrato circular
	var stats_panel := PanelContainer.new()
	stats_panel.position = Vector2(74, 14)
	stats_panel.custom_minimum_size = Vector2(316, 82)
	stats_panel.add_theme_stylebox_override("panel", _make_ornate_panel_style(26, 8))
	holder.add_child(stats_panel)

	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 4)
	stats_panel.add_child(v)

	var top_row := HBoxContainer.new()
	v.add_child(top_row)

	_hero_name_lbl = Label.new()
	_hero_name_lbl.text = "Heroi"
	_style_shadow_label(_hero_name_lbl, 15, COL_GOLD_BRIGHT)
	top_row.add_child(_hero_name_lbl)

	_hero_class_lbl = Label.new()
	_hero_class_lbl.text = "GUERREIRO"
	_hero_class_lbl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_hero_class_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_style_shadow_label(_hero_class_lbl, 11, Color(0.66, 0.86, 1.0))
	top_row.add_child(_hero_class_lbl)

	_hero_cp_lbl = Label.new()
	_hero_cp_lbl.text = "CP 1250"
	_style_shadow_label(_hero_cp_lbl, 13, Color(1.0, 0.84, 0.32))
	top_row.add_child(_hero_cp_lbl)

	# Barra de HP Rubi
	_hero_hp_bar = _make_glossy_bar(Color(0.82, 0.14, 0.16), Color(0.14, 0.04, 0.05, 0.95), 18)
	v.add_child(_hero_hp_bar)
	_hero_hp_lbl = Label.new()
	_hero_hp_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	_hero_hp_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_hero_hp_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_shadow_label(_hero_hp_lbl, 11, Color.WHITE)
	_hero_hp_bar.add_child(_hero_hp_lbl)

	# Barra de MP / Energia Safira
	_hero_mp_bar = _make_glossy_bar(Color(0.16, 0.46, 0.90), Color(0.04, 0.08, 0.16, 0.95), 9)
	_hero_mp_bar.max_value = 100.0
	_hero_mp_bar.value = 100.0
	v.add_child(_hero_mp_bar)

	_hero_meta_lbl = Label.new()
	_hero_meta_lbl.text = "Aco Sombrio: 0  |  Arma +0  |  ATK 24"
	_style_shadow_label(_hero_meta_lbl, 11, COL_MUTED)
	v.add_child(_hero_meta_lbl)

	# Retrato Circular Dourado com Brasao Alado (sobreposto a esquerda!)
	var p_wrap := Control.new()
	p_wrap.position = Vector2(0, 0)
	p_wrap.custom_minimum_size = Vector2(104, 104)
	p_wrap.size = Vector2(104, 104)
	holder.add_child(p_wrap)

	var p_img := TextureRect.new()
	p_img.set_anchors_preset(Control.PRESET_FULL_RECT)
	p_img.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	p_img.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	if _portrait_hero_tex != null:
		p_img.texture = _portrait_hero_tex
	p_wrap.add_child(p_img)

	var p_frame := TextureRect.new()
	p_frame.set_anchors_preset(Control.PRESET_FULL_RECT)
	p_frame.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	p_frame.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	if _portrait_frame_tex != null:
		p_frame.texture = _portrait_frame_tex
	p_wrap.add_child(p_frame)

	# Emblema de Nivel circular dourado
	var lv_badge := PanelContainer.new()
	lv_badge.position = Vector2(72, 72)
	lv_badge.custom_minimum_size = Vector2(28, 26)
	lv_badge.add_theme_stylebox_override("panel", _make_flat_box(Color(0.08, 0.06, 0.05, 0.96), COL_GOLD_BRIGHT, 2, 12))
	p_wrap.add_child(lv_badge)

	_hero_level_lbl = Label.new()
	_hero_level_lbl.text = "1"
	_hero_level_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_hero_level_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_shadow_label(_hero_level_lbl, 12, COL_GOLD_BRIGHT)
	lv_badge.add_child(_hero_level_lbl)


# =============================================================================
# 2. TARGET / WORLD BOSS FRAME (Top-Center)
# =============================================================================

func _build_target_frame() -> void:
	_target_panel = PanelContainer.new()
	_target_panel.set_anchors_preset(Control.PRESET_CENTER_TOP)
	_target_panel.offset_left = -185
	_target_panel.offset_right = 185
	_target_panel.offset_top = 14
	_target_panel.add_theme_stylebox_override("panel", _make_ornate_panel_style(16, 10))
	_target_panel.visible = false
	add_child(_target_panel)

	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 5)
	_target_panel.add_child(v)

	_target_name_lbl = Label.new()
	_target_name_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_style_shadow_label(_target_name_lbl, 14, COL_GOLD_BRIGHT)
	v.add_child(_target_name_lbl)

	_target_hp_bar = _make_glossy_bar(Color(0.86, 0.14, 0.16), Color(0.14, 0.04, 0.04, 0.95), 18)
	v.add_child(_target_hp_bar)

	_target_hp_lbl = Label.new()
	_target_hp_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	_target_hp_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_target_hp_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_shadow_label(_target_hp_lbl, 11, Color.WHITE)
	_target_hp_bar.add_child(_target_hp_lbl)


# =============================================================================
# 3. MENU SUPERIOR DIREITO + TRACKER DE MISSAO
# =============================================================================

func _build_top_right_and_quest() -> void:
	var root_v := VBoxContainer.new()
	root_v.set_anchors_preset(Control.PRESET_TOP_RIGHT)
	root_v.offset_left = -290
	root_v.offset_right = -16
	root_v.offset_top = 14
	root_v.add_theme_constant_override("separation", 8)
	add_child(root_v)

	# Barra de atalhos MMORPG compactos
	var nav_h := HBoxContainer.new()
	nav_h.alignment = BoxContainer.ALIGNMENT_END
	nav_h.add_theme_constant_override("separation", 5)
	root_v.add_child(nav_h)

	for item in [["[C] Classe", "CLASSES"], ["[I] Forja", "FORGE"], ["[M] Mercado", "MARKET"]]:
		var b := _make_styled_button(item[0], Vector2(86, 28))
		var modal_key: String = item[1]
		b.pressed.connect(func(): toggle_modal(modal_key))
		nav_h.add_child(b)

	# Controles de Camera e Auto-Combate
	var ctrl_h := HBoxContainer.new()
	ctrl_h.alignment = BoxContainer.ALIGNMENT_END
	ctrl_h.add_theme_constant_override("separation", 5)
	root_v.add_child(ctrl_h)

	var cam_btn := _make_styled_button("[V] Camera", Vector2(96, 26))
	cam_btn.pressed.connect(func(): camera_cycle_clicked.emit())
	ctrl_h.add_child(cam_btn)

	_auto_btn = _make_styled_button("[B] AUTO: OFF", Vector2(108, 26))
	_auto_btn.pressed.connect(func(): auto_toggled.emit())
	ctrl_h.add_child(_auto_btn)

	_cam_badge_lbl = Label.new()
	_cam_badge_lbl.text = "LINEAGE 3D"
	_cam_badge_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	_style_shadow_label(_cam_badge_lbl, 11, COL_MUTED)
	root_v.add_child(_cam_badge_lbl)

	# Card de Missao translucido elegante (estilo MIR4 / Avatara)
	var q_panel := PanelContainer.new()
	q_panel.add_theme_stylebox_override("panel", _make_flat_box(Color(0.05, 0.06, 0.11, 0.72), Color(0.76, 0.62, 0.28, 0.78), 1, 5))
	root_v.add_child(q_panel)

	var qv := VBoxContainer.new()
	qv.add_theme_constant_override("separation", 3)
	q_panel.add_child(qv)

	var q_tag := Label.new()
	q_tag.text = "MISSAO PRINCIPAL"
	_style_shadow_label(q_tag, 10, Color(0.45, 0.88, 1.0))
	qv.add_child(q_tag)

	_quest_title_lbl = Label.new()
	_quest_title_lbl.text = "Despertar do Aco Sombrio"
	_style_shadow_label(_quest_title_lbl, 13, COL_GOLD_BRIGHT)
	qv.add_child(_quest_title_lbl)

	_quest_desc_lbl = Label.new()
	_quest_desc_lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_style_shadow_label(_quest_desc_lbl, 11, COL_TEXT)
	qv.add_child(_quest_desc_lbl)


# =============================================================================
# 4. BANNERS DE INTERACAO [E] E EVENTOS EPICOS
# =============================================================================

func _build_interact_banner() -> void:
	_interact_banner = PanelContainer.new()
	_interact_banner.set_anchors_preset(Control.PRESET_CENTER_BOTTOM)
	_interact_banner.offset_left = -200
	_interact_banner.offset_right = 200
	_interact_banner.offset_top = -152
	_interact_banner.offset_bottom = -114
	_interact_banner.add_theme_stylebox_override("panel", _make_flat_box(Color(0.06, 0.07, 0.12, 0.88), COL_GOLD_BRIGHT, 2, 6))
	_interact_banner.visible = false
	add_child(_interact_banner)

	_interact_lbl = Label.new()
	_interact_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_interact_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_shadow_label(_interact_lbl, 13, COL_GOLD_BRIGHT)
	_interact_banner.add_child(_interact_lbl)


func _build_event_banner() -> void:
	_banner_panel = PanelContainer.new()
	_banner_panel.set_anchors_preset(Control.PRESET_CENTER_TOP)
	_banner_panel.offset_left = -290
	_banner_panel.offset_right = 290
	_banner_panel.offset_top = 88
	_banner_panel.add_theme_stylebox_override("panel", _make_ornate_panel_style(16, 10))
	_banner_panel.visible = false
	add_child(_banner_panel)

	_banner_lbl = Label.new()
	_banner_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_banner_lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_style_shadow_label(_banner_lbl, 15, COL_GOLD_BRIGHT)
	_banner_panel.add_child(_banner_lbl)


# =============================================================================
# 5. CHAT TRANSLUCIDO (Bottom-Left)
# =============================================================================

func _build_chat_panel() -> void:
	var panel := PanelContainer.new()
	panel.set_anchors_preset(Control.PRESET_BOTTOM_LEFT)
	panel.offset_left = 14
	panel.offset_right = 360
	panel.offset_top = -196
	panel.offset_bottom = -26
	panel.add_theme_stylebox_override("panel", _make_flat_box(Color(0.04, 0.05, 0.09, 0.56), Color(0.55, 0.45, 0.24, 0.48), 1, 5))
	add_child(panel)

	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 4)
	panel.add_child(v)

	_chat_log = RichTextLabel.new()
	_chat_log.bbcode_enabled = true
	_chat_log.scroll_following = true
	_chat_log.size_flags_vertical = Control.SIZE_EXPAND_FILL
	_chat_log.add_theme_font_size_override("normal_font_size", 12)
	_chat_log.add_theme_color_override("font_outline_color", Color(0.02, 0.02, 0.04, 0.92))
	_chat_log.add_theme_constant_override("outline_size", 2)
	v.add_child(_chat_log)

	_chat_input = LineEdit.new()
	_chat_input.placeholder_text = "[Enter] Chat ou comando (/classe, /mercado, /forjar)..."
	_chat_input.visible = false
	_chat_input.text_submitted.connect(func(txt: String):
		var clean := txt.strip_edges()
		if not clean.is_empty():
			chat_submitted.emit(clean)
		_chat_input.text = ""
		_chat_input.release_focus()
		_chat_input.visible = false
	)
	v.add_child(_chat_input)


# =============================================================================
# 6. HOTBAR ORNAMENTADA [Q] + [1..6] + BARRA DE XP INFERIOR
# =============================================================================

func _build_hotbar_and_xp() -> void:
	var dock := PanelContainer.new()
	dock.set_anchors_preset(Control.PRESET_CENTER_BOTTOM)
	dock.offset_left = -268
	dock.offset_right = 268
	dock.offset_top = -104
	dock.offset_bottom = -24
	dock.add_theme_stylebox_override("panel", _make_ornate_panel_style(16, 10))
	add_child(dock)

	var h := HBoxContainer.new()
	h.alignment = BoxContainer.ALIGNMENT_CENTER
	h.add_theme_constant_override("separation", 8)
	dock.add_child(h)

	# Slot [Q] Pocao de Cura com moldura dourada
	var pot_slot := _create_ornate_icon_slot("Q", "Pocao de Cura [Q]", "res://assets/icons/potion_hp.png")
	pot_slot.pressed.connect(func(): heal_clicked.emit())
	_potion_count_lbl = Label.new()
	_potion_count_lbl.text = "x3"
	_potion_count_lbl.set_anchors_preset(Control.PRESET_BOTTOM_RIGHT)
	_potion_count_lbl.offset_left = -30
	_potion_count_lbl.offset_top = -20
	_potion_count_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	_style_shadow_label(_potion_count_lbl, 11, Color(0.45, 1.0, 0.58))
	pot_slot.add_child(_potion_count_lbl)
	h.add_child(pot_slot)

	var sep := VSeparator.new()
	h.add_child(sep)

	# 6 Slots de Skills [1..6] — TODOS livres para testar e conjurar a qualquer momento!
	_skill_buttons.clear()
	_skill_cd_labels.clear()
	_skill_cd_overlays.clear()

	for i in range(6):
		var slot := _create_ornate_icon_slot(str(i + 1), "%s [%d]" % [SKILL_NAMES[i], i + 1], "res://assets/icons/skill_%d.png" % i)
		var idx: int = i
		slot.pressed.connect(func(): skill_clicked.emit(idx))
		h.add_child(slot)
		_skill_buttons.append(slot)
		_skill_cd_overlays.append(slot.get_meta("cd_overlay"))
		_skill_cd_labels.append(slot.get_meta("cd_label"))

	# Barra de XP Dourada na base da tela (estilo Lineage 2 / MIR4)
	_xp_bar = _make_glossy_bar(Color(0.88, 0.68, 0.22), Color(0.05, 0.05, 0.08, 0.94), 16)
	_xp_bar.set_anchors_preset(Control.PRESET_BOTTOM_WIDE)
	_xp_bar.offset_top = -18
	_xp_bar.offset_bottom = 0
	_xp_bar.max_value = 100.0
	_xp_bar.value = 34.0
	add_child(_xp_bar)

	_xp_lbl = Label.new()
	_xp_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	_xp_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_xp_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_shadow_label(_xp_lbl, 10, Color(0.98, 0.94, 0.80))
	_xp_bar.add_child(_xp_lbl)


func _create_ornate_icon_slot(hotkey: String, tooltip: String, icon_path: String) -> Button:
	var btn := Button.new()
	btn.custom_minimum_size = Vector2(60, 60)
	btn.tooltip_text = tooltip
	btn.add_theme_stylebox_override("normal", _make_flat_box(Color(0.04, 0.04, 0.07, 0.95), Color.TRANSPARENT, 0, 4))
	btn.add_theme_stylebox_override("hover", _make_flat_box(Color(0.18, 0.14, 0.08, 0.98), COL_GOLD_BRIGHT, 2, 4))
	btn.add_theme_stylebox_override("pressed", _make_flat_box(Color(0.30, 0.24, 0.12, 1.0), COL_GOLD_BRIGHT, 2, 4))

	# Icone pintado interno
	var icon := TextureRect.new()
	icon.set_anchors_preset(Control.PRESET_FULL_RECT)
	icon.offset_left = 5; icon.offset_top = 5; icon.offset_right = -5; icon.offset_bottom = -5
	icon.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	icon.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_COVERED
	icon.mouse_filter = Control.MOUSE_FILTER_IGNORE
	if ResourceLoader.exists(icon_path):
		icon.texture = load(icon_path)
	btn.add_child(icon)

	# Moldura metalica dourada pintada sobreposta!
	if _skill_frame_tex != null:
		var frame := TextureRect.new()
		frame.set_anchors_preset(Control.PRESET_FULL_RECT)
		frame.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
		frame.stretch_mode = TextureRect.STRETCH_SCALE
		frame.mouse_filter = Control.MOUSE_FILTER_IGNORE
		frame.texture = _skill_frame_tex
		btn.add_child(frame)

	# Overlay de Cooldown
	var cd_ov := ColorRect.new()
	cd_ov.set_anchors_preset(Control.PRESET_FULL_RECT)
	cd_ov.offset_left = 4; cd_ov.offset_top = 4; cd_ov.offset_right = -4; cd_ov.offset_bottom = -4
	cd_ov.color = Color(0.03, 0.03, 0.06, 0.74)
	cd_ov.mouse_filter = Control.MOUSE_FILTER_IGNORE
	cd_ov.visible = false
	btn.add_child(cd_ov)

	var cd_lbl := Label.new()
	cd_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	cd_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	cd_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	cd_lbl.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_style_shadow_label(cd_lbl, 16, COL_GOLD_BRIGHT)
	btn.add_child(cd_lbl)

	# Tecla de atalho no canto superior esquerdo
	var hk := Label.new()
	hk.text = hotkey
	hk.position = Vector2(7, 4)
	hk.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_style_shadow_label(hk, 11, COL_GOLD_BRIGHT)
	btn.add_child(hk)

	btn.set_meta("cd_overlay", cd_ov)
	btn.set_meta("cd_label", cd_lbl)
	return btn


# =============================================================================
# 7. MODAIS CLICAVEIS [C] AVATAR / [I] FORJA / [M] MERCADO
# =============================================================================

func _build_modal_system() -> void:
	_modal_backdrop = ColorRect.new()
	_modal_backdrop.set_anchors_preset(Control.PRESET_FULL_RECT)
	_modal_backdrop.color = Color(0.01, 0.02, 0.04, 0.68)
	_modal_backdrop.visible = false
	add_child(_modal_backdrop)

	var center := CenterContainer.new()
	center.set_anchors_preset(Control.PRESET_FULL_RECT)
	_modal_backdrop.add_child(center)

	var panel := PanelContainer.new()
	panel.custom_minimum_size = Vector2(640, 440)
	panel.add_theme_stylebox_override("panel", _make_ornate_panel_style(22, 18))
	center.add_child(panel)

	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 10)
	panel.add_child(v)

	var header := HBoxContainer.new()
	v.add_child(header)

	_modal_title_lbl = Label.new()
	_modal_title_lbl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_style_shadow_label(_modal_title_lbl, 18, COL_GOLD_BRIGHT)
	header.add_child(_modal_title_lbl)

	var close_btn := _make_styled_button("X", Vector2(34, 30))
	close_btn.pressed.connect(close_modal)
	header.add_child(close_btn)

	var scroll := ScrollContainer.new()
	scroll.size_flags_vertical = Control.SIZE_EXPAND_FILL
	v.add_child(scroll)

	_modal_content = VBoxContainer.new()
	_modal_content.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_modal_content.add_theme_constant_override("separation", 8)
	scroll.add_child(_modal_content)


func _rebuild_modal_body() -> void:
	for ch in _modal_content.get_children():
		ch.queue_free()

	if _active_modal == "CLASSES":
		var rows := [
			["GUERREIRO", "Espada Runica e armadura pesada de linha de frente.", "/classe guerreiro"],
			["ARCANISTA", "Cajado Arcano e magias de area de alto impacto.", "/classe arcanista"],
			["MINERADOR", "Bonus de extracao de Aco Sombrio na Mina.", "/classe minerador"],
			["FERREIRO", "Forja armas raras e realiza refino na Vila.", "/classe ferreiro"],
			["FERREIRO LENDARIO", "Armadura dourada e armas miticas negociaveis.", "/classe lendario"],
		]
		for r in rows:
			var card := PanelContainer.new()
			card.add_theme_stylebox_override("panel", _make_flat_box(Color(0.07, 0.08, 0.14, 0.92), Color(0.58, 0.46, 0.24), 1, 5))
			var h := HBoxContainer.new()
			card.add_child(h)
			var txt_v := VBoxContainer.new()
			txt_v.size_flags_horizontal = Control.SIZE_EXPAND_FILL
			var t1 := Label.new(); t1.text = r[0]; _style_shadow_label(t1, 14, COL_GOLD_BRIGHT)
			var t2 := Label.new(); t2.text = r[1]; _style_shadow_label(t2, 12, COL_MUTED)
			txt_v.add_child(t1); txt_v.add_child(t2)
			h.add_child(txt_v)
			var btn := _make_styled_button("ESCOLHER", Vector2(118, 36))
			var cmd: String = r[2]
			btn.pressed.connect(func(): slash_command_requested.emit(cmd))
			h.add_child(btn)
			_modal_content.add_child(card)

	elif _active_modal == "FORGE":
		var info := PanelContainer.new()
		info.add_theme_stylebox_override("panel", _make_flat_box(Color(0.07, 0.08, 0.14, 0.92), COL_GOLD, 1, 5))
		var iv := VBoxContainer.new()
		var l1 := Label.new(); l1.text = "ARMA EQUIPADA: " + _equipped_text; _style_shadow_label(l1, 13, COL_GOLD_BRIGHT)
		var l2 := Label.new(); l2.text = "MOCHILA: " + _stashed_text; _style_shadow_label(l2, 13, Color(0.68, 0.94, 1.0))
		iv.add_child(l1); iv.add_child(l2)
		info.add_child(iv)
		_modal_content.add_child(info)

		var act_h := HBoxContainer.new()
		act_h.add_theme_constant_override("separation", 10)
		var b_forge := _make_styled_button("FORJAR ARMA (8 ACO)", Vector2(280, 42))
		b_forge.pressed.connect(func(): slash_command_requested.emit("/forjar"))
		var b_equip := _make_styled_button("EQUIPAR DA MOCHILA", Vector2(280, 42))
		b_equip.pressed.connect(func(): slash_command_requested.emit("/equipar"))
		act_h.add_child(b_forge); act_h.add_child(b_equip)
		_modal_content.add_child(act_h)

		var eff_lv: int = maxi(int(_last_prog.get("combat_level", 1)), int(_last_prog.get("mining_level", 1)))
		var gate_lbl := Label.new()
		gate_lbl.text = "Mercado liberado (Nv.%d >= Nv.%d)" % [eff_lv, _min_sell_level] if eff_lv >= _min_sell_level else "Venda no Mercado exige Nivel %d+ (Atual: %d)" % [_min_sell_level, eff_lv]
		_style_shadow_label(gate_lbl, 12, Color(0.45, 1.0, 0.58) if eff_lv >= _min_sell_level else Color(1.0, 0.48, 0.36))
		_modal_content.add_child(gate_lbl)

		var sell_h := HBoxContainer.new()
		sell_h.add_theme_constant_override("separation", 8)
		var b_minus := _make_styled_button("-5", Vector2(54, 38))
		b_minus.pressed.connect(func(): _sell_price = maxi(5, _sell_price - 5); _rebuild_modal_body())
		var p_lbl := Label.new(); p_lbl.text = " %d ACO " % _sell_price; _style_shadow_label(p_lbl, 14, COL_GOLD_BRIGHT)
		var b_plus := _make_styled_button("+5", Vector2(54, 38))
		b_plus.pressed.connect(func(): _sell_price = mini(500, _sell_price + 5); _rebuild_modal_body())
		var b_sell := _make_styled_button("ANUNCIAR POR %d ACO" % _sell_price, Vector2(300, 38))
		b_sell.pressed.connect(func(): slash_command_requested.emit("/vender %d" % _sell_price))
		sell_h.add_child(b_minus); sell_h.add_child(p_lbl); sell_h.add_child(b_plus); sell_h.add_child(b_sell)
		_modal_content.add_child(sell_h)

	elif _active_modal == "MARKET":
		var ref_btn := _make_styled_button("ATUALIZAR ANUNCIOS", Vector2(200, 32))
		ref_btn.pressed.connect(func(): slash_command_requested.emit("/mercado"))
		_modal_content.add_child(ref_btn)

		if _market_items.is_empty():
			var empty := Label.new()
			empty.text = "Nenhum item listado no momento.\nJogadores Nv.%d+ podem anunciar armas em [I] FORJA." % _min_sell_level
			_style_shadow_label(empty, 13, COL_MUTED)
			_modal_content.add_child(empty)
		else:
			for it in _market_items:
				var row := PanelContainer.new()
				row.add_theme_stylebox_override("panel", _make_flat_box(Color(0.07, 0.08, 0.14, 0.92), Color(0.55, 0.46, 0.25), 1, 5))
				var h := HBoxContainer.new()
				row.add_child(h)
				var lbl := Label.new()
				lbl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
				lbl.text = "#%d [%s] %s (+%d ATK)  |  %d Aco  |  Vend: %s" % [it["id"], it["rarity"], it["name"], it["atk"], it["price"], it["seller"]]
				_style_shadow_label(lbl, 12, COL_GOLD_BRIGHT)
				h.add_child(lbl)
				var buy := _make_styled_button("COMPRAR", Vector2(110, 34))
				var lid: int = it["id"]
				buy.pressed.connect(func(): slash_command_requested.emit("/comprar %d" % lid))
				h.add_child(buy)
				_modal_content.add_child(row)


# =============================================================================
# 8. TELA INICIAL DE CONEXAO (Estilo Dark-Fantasy Lineage / Avatara)
# =============================================================================

func _build_login_overlay() -> void:
	_login_overlay = ColorRect.new()
	_login_overlay.set_anchors_preset(Control.PRESET_FULL_RECT)
	_login_overlay.color = Color(0.02, 0.03, 0.06, 0.62)
	add_child(_login_overlay)

	var center := CenterContainer.new()
	center.set_anchors_preset(Control.PRESET_FULL_RECT)
	_login_overlay.add_child(center)

	var panel := PanelContainer.new()
	panel.custom_minimum_size = Vector2(440, 370)
	panel.add_theme_stylebox_override("panel", _make_ornate_panel_style(26, 22))
	center.add_child(panel)

	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 12)
	panel.add_child(v)

	var title := Label.new()
	title.text = "CHRONICLES OF DARKSTEEL"
	title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_style_shadow_label(title, 22, COL_GOLD_BRIGHT)
	v.add_child(title)

	var sub := Label.new()
	sub.text = "MMORPG 3D Autoritativo  •  Edicao Avatara / Lineage"
	sub.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_style_shadow_label(sub, 12, COL_MUTED)
	v.add_child(sub)

	_name_edit = LineEdit.new()
	_name_edit.text = "Paladino"
	_name_edit.placeholder_text = "Nome do seu Personagem"
	v.add_child(_name_edit)

	_host_edit = LineEdit.new()
	_host_edit.text = "127.0.0.1:7777"
	_host_edit.placeholder_text = "Servidor (ex: 127.0.0.1:7777)"
	v.add_child(_host_edit)

	var btn_enter := _make_styled_button("ENTRAR NO MUNDO (ONLINE)", Vector2(0, 44))
	btn_enter.pressed.connect(func():
		var parts := _host_edit.text.strip_edges().split(":")
		var h: String = parts[0] if parts.size() >= 1 and not parts[0].is_empty() else "127.0.0.1"
		var p: int = int(parts[1]) if parts.size() >= 2 else 7777
		_login_status_lbl.text = "Conectando em %s:%d..." % [h, p]
		login_requested.emit(h, p, _name_edit.text.strip_edges())
	)
	v.add_child(btn_enter)

	var btn_off := _make_styled_button("PREVIEW OFFLINE (TESTAR SKILLS & MAPA)", Vector2(0, 38))
	btn_off.pressed.connect(func():
		hide_login_overlay()
		offline_requested.emit(_name_edit.text.strip_edges())
	)
	v.add_child(btn_off)

	_login_status_lbl = Label.new()
	_login_status_lbl.text = "Dica: inicie .\\gradlew.bat :mmo-server:run para jogar online."
	_login_status_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_login_status_lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_style_shadow_label(_login_status_lbl, 11, COL_MUTED)
	v.add_child(_login_status_lbl)


# =============================================================================
# PARSERS DE RESPOSTAS DO SERVIDOR JAVA
# =============================================================================

func _parse_class_message(msg: String) -> void:
	var m := "[CLASSE] Agora voce e "
	var idx := msg.find(m)
	if idx >= 0:
		var end := msg.find("!", idx + m.length())
		if end > idx:
			_current_class = msg.substr(idx + m.length(), end - (idx + m.length())).strip_edges().to_upper()
		return
	var c := "[CLASSE] Atual: "
	var ci := msg.find(c)
	if ci >= 0:
		var end2 := msg.find(" |", ci + c.length())
		if end2 > ci:
			_current_class = msg.substr(ci + c.length(), end2 - (ci + c.length())).strip_edges().to_upper()


func _parse_bag_message(msg: String) -> void:
	var eq_i := msg.find("Equip:")
	var mo_i := msg.find(" | Mochila:")
	var min_i := msg.find(" | MinVendaNv:")
	if eq_i >= 0 and mo_i > eq_i:
		_equipped_text = msg.substr(eq_i + 6, mo_i - (eq_i + 6)).strip_edges()
	if mo_i >= 0:
		var end_mo: int = min_i if min_i > mo_i else msg.length()
		_stashed_text = msg.substr(mo_i + 11, end_mo - (mo_i + 11)).strip_edges()
	if min_i >= 0:
		_min_sell_level = int(msg.substr(min_i + 14).strip_edges())


func _parse_market_item(msg: String) -> void:
	var rx := RegEx.new()
	rx.compile("#(\\d+)\\s+\\[([^\\]]+)\\]\\s+(.+?)\\s+\\(\\+(\\d+)\\s+ATK\\)\\s+por\\s+(\\d+)\\s+Aco\\s+\\(vendedor:\\s+([^)]+)\\)")
	var res := rx.search(msg)
	if res == null:
		return
	var item := {
		"id": int(res.get_string(1)),
		"rarity": res.get_string(2),
		"name": res.get_string(3),
		"atk": int(res.get_string(4)),
		"price": int(res.get_string(5)),
		"seller": res.get_string(6)
	}
	_market_items.append(item)
