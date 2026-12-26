class_name MmoHud
extends CanvasLayer

## HUD Clean estilo AVATARA + MIR4:
## - Topo esquerdo limpo (Nivel + CP + Zona Segura + barras finas HP/MP + card de Missao translucido)
## - Topo centro limpo (Barra de Alvo / World Boss)
## - Topo direito minimalista (Icones de menu sem caixas pesadas + Minimapa quadrado ao vivo estilo Avatara)
## - Centro inferior com MEDALHOES CIRCULARES de Skills [1..6] + Pocao [Q] + AUTO [B] flutuando limpos
## - Chat transparente flutuante no canto inferior esquerdo + barra de status/EXP ultra-fina na base

signal login_requested(host: String, port: int, player_name: String)
signal offline_requested(player_name: String)
signal skill_clicked(slot_index: int)
signal heal_clicked()
signal auto_toggled()
signal camera_cycle_clicked()
signal slash_command_requested(command: String)
signal chat_submitted(text: String)

const COL_GOLD := Color(0.92, 0.78, 0.42, 1.0)
const COL_GOLD_BRIGHT := Color(1.0, 0.92, 0.62, 1.0)
const COL_TEXT := Color(0.96, 0.96, 0.94, 1.0)
const COL_MUTED := Color(0.76, 0.78, 0.84, 1.0)

const SKILL_NAMES := [
	"Golpe Runico",
	"Corte Giratorio",
	"Quebra-Terra",
	"Lamina Sombria",
	"Tempestade Arcana",
	"Juizo Mitico"
]

const SKILL_COOLDOWNS := [0.45, 2.2, 3.2, 2.8, 4.0, 5.5]

# Top-Left (Clean Avatara/MIR4)
var _hero_lv_lbl: Label
var _hero_cp_lbl: Label
var _hero_zone_lbl: Label
var _hero_hp_bar: ProgressBar
var _hero_hp_lbl: Label
var _hero_mp_bar: ProgressBar
var _hero_mp_lbl: Label
var _quest_title_lbl: Label
var _quest_desc_lbl: Label

# Top-Center Target
var _target_root: VBoxContainer
var _target_name_lbl: Label
var _target_hp_bar: ProgressBar
var _target_hp_lbl: Label

# Top-Right Minimap
var _minimap: Control
var _minimap_zone_lbl: Label
var _minimap_entities: Array[Dictionary] = []
var _minimap_player_pos: Vector3 = Vector3.ZERO
var _minimap_player_yaw: float = 0.0

# Interact & Event Banner
var _interact_banner: PanelContainer
var _interact_lbl: Label
var _banner_panel: PanelContainer
var _banner_lbl: Label
var _banner_timer: float = 0.0

# Chat Transparente (Bottom-Left)
var _chat_log: RichTextLabel
var _chat_input: LineEdit

# Circular Skill Medallions (Bottom-Center)
var _auto_orb: Button
var _auto_orb_lbl: Label
var _potion_count_lbl: Label
var _skill_buttons: Array[Button] = []
var _skill_cd_labels: Array[Label] = []
var _skill_cd_panels: Array[Panel] = []
var _skill_cds: PackedFloat32Array = PackedFloat32Array([0, 0, 0, 0, 0, 0])

# Bottom Ultra-Slim Status & XP Strip
var _xp_bar: ProgressBar
var _status_left_lbl: Label
var _status_right_lbl: Label

# Modais [C]/[I]/[M]
var _modal_backdrop: ColorRect
var _modal_title_lbl: Label
var _modal_content: VBoxContainer
var _active_modal: String = ""

# Tela de Login Clean
var _login_overlay: ColorRect
var _host_edit: LineEdit
var _name_edit: LineEdit
var _login_status_lbl: Label

# Estado
var _current_class: String = "GUERREIRO"
var _status_summary: String = "ATK:25 | DEF:25 | ACC:1130 | EVA:710 | CRIT:11%"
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
	_build_top_left_clean()
	_build_top_center_target()
	_build_top_right_menu_and_minimap()
	_build_interact_banner()
	_build_event_banner()
	_build_floating_chat()
	_build_circular_skill_bar()
	_build_bottom_status_strip()
	_build_modal_system()
	_build_login_overlay()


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


func update_minimap(player_pos: Vector3, player_yaw: float, entities_data: Array[Dictionary]) -> void:
	_minimap_player_pos = player_pos
	_minimap_player_yaw = player_yaw
	_minimap_entities = entities_data
	var in_safe := Vector2(player_pos.x, player_pos.z).length() <= 11.5
	_hero_zone_lbl.text = "● Zona Segura" if in_safe else "● Zona de Combate"
	_hero_zone_lbl.add_theme_color_override("font_color", Color(0.42, 0.96, 0.56) if in_safe else Color(1.0, 0.45, 0.36))
	_minimap_zone_lbl.text = "Zona Segura" if in_safe else "Vale Sombrio"
	_minimap_zone_lbl.add_theme_color_override("font_color", Color(0.42, 0.96, 0.56) if in_safe else Color(1.0, 0.65, 0.36))
	if _minimap != null:
		_minimap.queue_redraw()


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

	_hero_lv_lbl.text = "Nv. %d" % lv
	_hero_cp_lbl.text = "⚔ %d" % cp
	_hero_hp_bar.max_value = maxf(1.0, float(max_hp))
	_hero_hp_bar.value = float(hp)
	_hero_hp_lbl.text = "%d / %d" % [hp, max_hp]
	_hero_mp_bar.value = 100.0
	_hero_mp_lbl.text = "100 / 100"
	_potion_count_lbl.text = "%d" % pots

	# Estilo do orbe AUTO [B]
	var auto_ring := Color(0.32, 0.96, 1.0) if auto_on else Color(0.65, 0.68, 0.75, 0.85)
	_auto_orb.add_theme_stylebox_override("normal", _make_circle_box(Color(0.06, 0.14, 0.22, 0.88) if auto_on else Color(0.06, 0.08, 0.12, 0.72), auto_ring, 2))
	_auto_orb_lbl.text = "AUTO\nON" if auto_on else "AUTO\n[B]"
	_auto_orb_lbl.add_theme_color_override("font_color", Color(0.45, 1.0, 0.96) if auto_on else COL_TEXT)

	# Barra de status limpa na base
	var xp_pct: float = clampf(float((lv * 37 + ore * 7) % 100), 14.0, 96.0)
	_xp_bar.value = xp_pct
	_status_left_lbl.text = "EXP %.1f%%   |   %s (%s)   |   Aco Sombrio: %d" % [xp_pct, player_name, _current_class, ore]
	_status_right_lbl.text = "Arma +%d  (ATK %d)   |   %s" % [refine, atk, cam_label]

	if lv < 2 and ore < 5:
		_quest_title_lbl.text = "Despertar do Aco Sombrio"
		_quest_desc_lbl.text = "Use skills [1..6], cace Goblins a Leste ou minere Aco [E]."
	elif refine < 1:
		_quest_title_lbl.text = "A Forja da Vila"
		_quest_desc_lbl.text = "Fale com o Ferreiro [E] ou abra [I] Forja para refinar."
	else:
		_quest_title_lbl.text = "Cacada ao Rei Goblin"
		_quest_desc_lbl.text = "Derrote o World Boss nas Ruinas a Nordeste pelo Bau Dourado!"


func update_target(target: EntityVisual) -> void:
	if target == null:
		_target_root.visible = false
		return
	_target_root.visible = true
	var tag: String = "BOSS  " if target.is_boss else "Nv.3  "
	_target_name_lbl.text = tag + target.display_name
	_target_name_lbl.add_theme_color_override("font_color", Color(1.0, 0.48, 0.28) if target.is_boss else COL_TEXT)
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
	if message.contains("[STATUS]"):
		_status_summary = message.replace("[STATUS]", "").strip_edges()
		if _active_modal == "CLASSES":
			_rebuild_modal_body()
	if message.contains("[CLASSE]"):
		_parse_class_message(message)
	if message.contains("[BOLSA]") or message.contains("[MOCHILA]"):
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

	var hex := "#f0f0ec"
	if sender == "Sistema":
		hex = "#f5dc84"
	elif sender == "Combate":
		hex = "#ffa882"
	var line: String = message if sender == "Sistema" or sender == "Combate" else ("%s: %s" % [sender, message])
	_chat_log.append_text("[color=%s]%s[/color]\n" % [hex, line.replace("[", "[lb]")])


func show_event_banner(text: String) -> void:
	_banner_lbl.text = text
	_banner_panel.visible = true
	_banner_timer = 4.0


func toggle_modal(which: String) -> void:
	if _active_modal == which:
		close_modal()
		return
	_active_modal = which
	_modal_backdrop.visible = true
	if which == "CLASSES":
		_modal_title_lbl.text = "AVATAR, STATUS & CLASSES"
		slash_command_requested.emit("/status")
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
				_skill_cd_panels[i].visible = true
				_skill_cd_labels[i].text = "%.1f" % _skill_cds[i]
			else:
				_skill_cd_panels[i].visible = false
				_skill_cd_labels[i].text = ""
	if _banner_timer > 0.0:
		_banner_timer -= delta
		if _banner_timer <= 0.0:
			_banner_panel.visible = false


# =============================================================================
# HELPERS DE ESTILO CLEAN (AVATARA / MIR4)
# =============================================================================

func _make_glass_box(bg: Color, border: Color = Color.TRANSPARENT, bw: int = 0, radius: int = 4) -> StyleBoxFlat:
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
	sb.content_margin_left = 10
	sb.content_margin_right = 10
	sb.content_margin_top = 6
	sb.content_margin_bottom = 6
	return sb


func _make_circle_box(bg: Color, border: Color, bw: int = 2) -> StyleBoxFlat:
	var sb := StyleBoxFlat.new()
	sb.bg_color = bg
	sb.border_color = border
	sb.border_width_left = bw
	sb.border_width_top = bw
	sb.border_width_right = bw
	sb.border_width_bottom = bw
	sb.corner_radius_top_left = 40
	sb.corner_radius_top_right = 40
	sb.corner_radius_bottom_left = 40
	sb.corner_radius_bottom_right = 40
	return sb


func _style_clean_label(lbl: Label, size: int, color: Color = COL_TEXT) -> void:
	lbl.add_theme_font_size_override("font_size", size)
	lbl.add_theme_color_override("font_color", color)
	lbl.add_theme_color_override("font_outline_color", Color(0.02, 0.03, 0.05, 0.92))
	lbl.add_theme_constant_override("outline_size", 3)


func _make_slim_bar(fill_col: Color, bg_col: Color, h: float) -> ProgressBar:
	var bar := ProgressBar.new()
	bar.show_percentage = false
	bar.custom_minimum_size = Vector2(0, h)
	var bg := _make_glass_box(bg_col, Color(1.0, 1.0, 1.0, 0.14), 1, 2)
	bg.content_margin_left = 0; bg.content_margin_right = 0; bg.content_margin_top = 0; bg.content_margin_bottom = 0
	var fg := _make_glass_box(fill_col, Color.TRANSPARENT, 0, 2)
	fg.content_margin_left = 0; fg.content_margin_right = 0; fg.content_margin_top = 0; fg.content_margin_bottom = 0
	bar.add_theme_stylebox_override("background", bg)
	bar.add_theme_stylebox_override("fill", fg)
	return bar


func _make_ghost_button(txt: String, min_size: Vector2) -> Button:
	var b := Button.new()
	b.text = txt
	b.custom_minimum_size = min_size
	b.add_theme_font_size_override("font_size", 12)
	b.add_theme_color_override("font_color", COL_TEXT)
	b.add_theme_color_override("font_hover_color", COL_GOLD_BRIGHT)
	b.add_theme_color_override("font_outline_color", Color(0.02, 0.03, 0.05, 0.94))
	b.add_theme_constant_override("outline_size", 3)
	b.add_theme_stylebox_override("normal", _make_glass_box(Color(0.05, 0.07, 0.10, 0.36), Color(1.0, 1.0, 1.0, 0.12), 1, 4))
	b.add_theme_stylebox_override("hover", _make_glass_box(Color(0.14, 0.16, 0.22, 0.65), COL_GOLD, 1, 4))
	b.add_theme_stylebox_override("pressed", _make_glass_box(Color(0.24, 0.20, 0.12, 0.80), COL_GOLD_BRIGHT, 1, 4))
	return b


# =============================================================================
# 1. TOPO ESQUERDO CLEAN (MIR4 + AVATARA: Nv, CP, HP/MP finas + Missao)
# =============================================================================

func _build_top_left_clean() -> void:
	var v := VBoxContainer.new()
	v.position = Vector2(18, 12)
	v.custom_minimum_size = Vector2(268, 0)
	v.add_theme_constant_override("separation", 5)
	add_child(v)

	# Linha 1: Nivel + CP + Zona (estilo MIR4)
	var head := HBoxContainer.new()
	head.add_theme_constant_override("separation", 10)
	v.add_child(head)

	_hero_lv_lbl = Label.new()
	_hero_lv_lbl.text = "Nv. 1"
	_style_clean_label(_hero_lv_lbl, 17, COL_GOLD_BRIGHT)
	head.add_child(_hero_lv_lbl)

	_hero_cp_lbl = Label.new()
	_hero_cp_lbl.text = "⚔ 1250"
	_style_clean_label(_hero_cp_lbl, 16, COL_TEXT)
	head.add_child(_hero_cp_lbl)

	_hero_zone_lbl = Label.new()
	_hero_zone_lbl.text = "● Zona Segura"
	_hero_zone_lbl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_hero_zone_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	_style_clean_label(_hero_zone_lbl, 11, Color(0.42, 0.96, 0.56))
	head.add_child(_hero_zone_lbl)

	# Barra de HP limpa e nitida
	_hero_hp_bar = _make_slim_bar(Color(0.84, 0.16, 0.16), Color(0.08, 0.08, 0.10, 0.72), 16)
	v.add_child(_hero_hp_bar)
	_hero_hp_lbl = Label.new()
	_hero_hp_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	_hero_hp_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_hero_hp_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_clean_label(_hero_hp_lbl, 11, Color.WHITE)
	_hero_hp_bar.add_child(_hero_hp_lbl)

	# Barra de MP fina azul
	_hero_mp_bar = _make_slim_bar(Color(0.16, 0.50, 0.94), Color(0.06, 0.08, 0.12, 0.72), 12)
	_hero_mp_bar.max_value = 100.0
	_hero_mp_bar.value = 100.0
	v.add_child(_hero_mp_bar)
	_hero_mp_lbl = Label.new()
	_hero_mp_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	_hero_mp_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_hero_mp_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_clean_label(_hero_mp_lbl, 9, Color(0.90, 0.95, 1.0))
	_hero_mp_bar.add_child(_hero_mp_lbl)

	# Espacamento pequeno ate o card de Missao (igual ao Avatara!)
	var sp := Control.new()
	sp.custom_minimum_size = Vector2(0, 10)
	v.add_child(sp)

	var q_tab := Label.new()
	q_tab.text = "Missao"
	_style_clean_label(q_tab, 12, COL_GOLD_BRIGHT)
	v.add_child(q_tab)

	var q_panel := PanelContainer.new()
	q_panel.add_theme_stylebox_override("panel", _make_glass_box(Color(0.05, 0.06, 0.09, 0.52), Color(0.90, 0.78, 0.42, 0.28), 1, 3))
	v.add_child(q_panel)

	var qv := VBoxContainer.new()
	qv.add_theme_constant_override("separation", 3)
	q_panel.add_child(qv)

	_quest_title_lbl = Label.new()
	_quest_title_lbl.text = "Despertar do Aco Sombrio"
	_style_clean_label(_quest_title_lbl, 13, COL_GOLD_BRIGHT)
	qv.add_child(_quest_title_lbl)

	_quest_desc_lbl = Label.new()
	_quest_desc_lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_style_clean_label(_quest_desc_lbl, 11, Color(0.90, 0.90, 0.88))
	qv.add_child(_quest_desc_lbl)


# =============================================================================
# 2. TOPO CENTRO CLEAN (Alvo / World Boss estilo MIR4)
# =============================================================================

func _build_top_center_target() -> void:
	_target_root = VBoxContainer.new()
	_target_root.set_anchors_preset(Control.PRESET_CENTER_TOP)
	_target_root.offset_left = -155
	_target_root.offset_right = 155
	_target_root.offset_top = 14
	_target_root.add_theme_constant_override("separation", 4)
	_target_root.visible = false
	add_child(_target_root)

	_target_name_lbl = Label.new()
	_target_name_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_style_clean_label(_target_name_lbl, 14, COL_TEXT)
	_target_root.add_child(_target_name_lbl)

	_target_hp_bar = _make_slim_bar(Color(0.86, 0.16, 0.16), Color(0.08, 0.08, 0.10, 0.78), 15)
	_target_root.add_child(_target_hp_bar)

	_target_hp_lbl = Label.new()
	_target_hp_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	_target_hp_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_target_hp_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_clean_label(_target_hp_lbl, 10, Color.WHITE)
	_target_hp_bar.add_child(_target_hp_lbl)


# =============================================================================
# 3. TOPO DIREITO MINIMALISTA + MINIMAPA AO VIVO (ESTILO AVATARA)
# =============================================================================

func _build_top_right_menu_and_minimap() -> void:
	var root_v := VBoxContainer.new()
	root_v.set_anchors_preset(Control.PRESET_TOP_RIGHT)
	root_v.offset_left = -320
	root_v.offset_right = -16
	root_v.offset_top = 12
	root_v.add_theme_constant_override("separation", 8)
	add_child(root_v)

	# Menu minimalista sem caixas pesadas
	var nav_h := HBoxContainer.new()
	nav_h.alignment = BoxContainer.ALIGNMENT_END
	nav_h.add_theme_constant_override("separation", 6)
	root_v.add_child(nav_h)

	for item in [["Classe [C]", "CLASSES"], ["Forja [I]", "FORGE"], ["Mercado [M]", "MARKET"]]:
		var b := _make_ghost_button(item[0], Vector2(78, 28))
		var modal_key: String = item[1]
		b.pressed.connect(func(): toggle_modal(modal_key))
		nav_h.add_child(b)

	var cam_btn := _make_ghost_button("Cam [V]", Vector2(64, 28))
	cam_btn.pressed.connect(func(): camera_cycle_clicked.emit())
	nav_h.add_child(cam_btn)

	# Minimapa Quadrado Limpo (igual ao Avatara!)
	var map_wrap := HBoxContainer.new()
	map_wrap.alignment = BoxContainer.ALIGNMENT_END
	root_v.add_child(map_wrap)

	var map_panel := PanelContainer.new()
	map_panel.custom_minimum_size = Vector2(156, 156)
	var ms := _make_glass_box(Color(0.06, 0.08, 0.11, 0.66), Color(0.90, 0.80, 0.48, 0.45), 1, 4)
	ms.content_margin_left = 3; ms.content_margin_right = 3; ms.content_margin_top = 3; ms.content_margin_bottom = 3
	map_panel.add_theme_stylebox_override("panel", ms)
	map_wrap.add_child(map_panel)

	var map_inner := Control.new()
	map_inner.set_anchors_preset(Control.PRESET_FULL_RECT)
	map_inner.clip_contents = true
	map_panel.add_child(map_inner)

	_minimap = Control.new()
	_minimap.set_anchors_preset(Control.PRESET_FULL_RECT)
	_minimap.draw.connect(_draw_minimap)
	map_inner.add_child(_minimap)

	_minimap_zone_lbl = Label.new()
	_minimap_zone_lbl.text = "Zona Segura"
	_minimap_zone_lbl.position = Vector2(6, 4)
	_style_clean_label(_minimap_zone_lbl, 11, Color(0.42, 0.96, 0.56))
	map_inner.add_child(_minimap_zone_lbl)


func _draw_minimap() -> void:
	if _minimap == null:
		return
	var sz: Vector2 = _minimap.size
	var half: Vector2 = sz * 0.5
	var scale_f: float = sz.x / 76.0

	# Fundo pergaminho-escuro sutil
	_minimap.draw_rect(Rect2(Vector2.ZERO, sz), Color(0.11, 0.13, 0.14, 0.82))
	# Regiao da Vila (Zona Segura)
	_minimap.draw_circle(half, 11.5 * scale_f, Color(0.24, 0.34, 0.26, 0.55))
	# Regiao da Mina de Aco Sombrio (Oeste)
	_minimap.draw_circle(half + Vector2(-12.0, -8.0) * scale_f, 6.0 * scale_f, Color(0.16, 0.36, 0.48, 0.55))
	# Regiao da Arena do Rei Goblin (Nordeste)
	_minimap.draw_circle(half + Vector2(24.0, -22.0) * scale_f, 9.5 * scale_f, Color(0.42, 0.16, 0.14, 0.60))

	# Entidades ao vivo
	for e in _minimap_entities:
		var ep: Vector3 = e["pos"]
		var pt: Vector2 = half + Vector2(ep.x, ep.z) * scale_f
		var etype: int = int(e["type"])
		var is_b: bool = bool(e["boss"])
		var col := Color(0.45, 0.95, 0.55)
		var r := 2.8
		if is_b:
			col = Color(1.0, 0.45, 0.16)
			r = 4.6
		elif etype == MmoNetClient.TYPE_MONSTER:
			col = Color(0.96, 0.26, 0.26)
			r = 3.0
		elif etype == MmoNetClient.TYPE_NPC:
			col = Color(1.0, 0.86, 0.36)
			r = 3.2
		elif etype == MmoNetClient.TYPE_RESOURCE_NODE:
			col = Color(0.32, 0.86, 1.0)
			r = 2.6
		_minimap.draw_circle(pt, r, col)

	# Seta dourada do jogador
	var pp: Vector2 = half + Vector2(_minimap_player_pos.x, _minimap_player_pos.z) * scale_f
	var fwd := Vector2(sin(_minimap_player_yaw), cos(_minimap_player_yaw)).normalized()
	var right := Vector2(-fwd.y, fwd.x)
	var tri := PackedVector2Array([
		pp + fwd * 6.5,
		pp - fwd * 4.0 + right * 4.2,
		pp - fwd * 4.0 - right * 4.2
	])
	_minimap.draw_colored_polygon(tri, Color(1.0, 0.90, 0.34))


# =============================================================================
# 4. BANNERS CLEAN
# =============================================================================

func _build_interact_banner() -> void:
	_interact_banner = PanelContainer.new()
	_interact_banner.set_anchors_preset(Control.PRESET_CENTER_BOTTOM)
	_interact_banner.offset_left = -180
	_interact_banner.offset_right = 180
	_interact_banner.offset_top = -146
	_interact_banner.offset_bottom = -112
	_interact_banner.add_theme_stylebox_override("panel", _make_glass_box(Color(0.05, 0.07, 0.10, 0.72), COL_GOLD, 1, 16))
	_interact_banner.visible = false
	add_child(_interact_banner)

	_interact_lbl = Label.new()
	_interact_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_interact_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_clean_label(_interact_lbl, 13, COL_GOLD_BRIGHT)
	_interact_banner.add_child(_interact_lbl)


func _build_event_banner() -> void:
	_banner_panel = PanelContainer.new()
	_banner_panel.set_anchors_preset(Control.PRESET_CENTER_TOP)
	_banner_panel.offset_left = -260
	_banner_panel.offset_right = 260
	_banner_panel.offset_top = 74
	_banner_panel.add_theme_stylebox_override("panel", _make_glass_box(Color(0.05, 0.06, 0.10, 0.76), COL_GOLD, 1, 6))
	_banner_panel.visible = false
	add_child(_banner_panel)

	_banner_lbl = Label.new()
	_banner_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_banner_lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_style_clean_label(_banner_lbl, 14, COL_GOLD_BRIGHT)
	_banner_panel.add_child(_banner_lbl)


# =============================================================================
# 5. CHAT TRANSPARENTE FLUTUANTE (ESTILO MIR4)
# =============================================================================

func _build_floating_chat() -> void:
	var v := VBoxContainer.new()
	v.set_anchors_preset(Control.PRESET_BOTTOM_LEFT)
	v.offset_left = 18
	v.offset_right = 340
	v.offset_top = -170
	v.offset_bottom = -30
	v.add_theme_constant_override("separation", 4)
	add_child(v)

	_chat_log = RichTextLabel.new()
	_chat_log.bbcode_enabled = true
	_chat_log.scroll_following = true
	_chat_log.size_flags_vertical = Control.SIZE_EXPAND_FILL
	_chat_log.add_theme_font_size_override("normal_font_size", 12)
	_chat_log.add_theme_color_override("font_outline_color", Color(0.01, 0.02, 0.03, 0.95))
	_chat_log.add_theme_constant_override("outline_size", 3)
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
# 6. MEDALHOES CIRCULARES DE SKILLS NO CENTRO (AVATARA + MIR4 CLEAN!)
# =============================================================================

func _build_circular_skill_bar() -> void:
	# Flutua limpo no centro inferior, SEM caixa pesada em volta!
	var h := HBoxContainer.new()
	h.set_anchors_preset(Control.PRESET_CENTER_BOTTOM)
	h.offset_left = -310
	h.offset_right = 310
	h.offset_top = -104
	h.offset_bottom = -30
	h.alignment = BoxContainer.ALIGNMENT_CENTER
	h.add_theme_constant_override("separation", 12)
	add_child(h)

	# Orbe circular AUTO [B] (estilo MIR4)
	_auto_orb = Button.new()
	_auto_orb.custom_minimum_size = Vector2(56, 56)
	_auto_orb.tooltip_text = "Combate Automatico [B]"
	_auto_orb.add_theme_stylebox_override("normal", _make_circle_box(Color(0.06, 0.08, 0.12, 0.72), Color(0.65, 0.68, 0.75, 0.85), 2))
	_auto_orb.add_theme_stylebox_override("hover", _make_circle_box(Color(0.12, 0.18, 0.24, 0.85), COL_GOLD_BRIGHT, 2))
	_auto_orb.add_theme_stylebox_override("pressed", _make_circle_box(Color(0.16, 0.24, 0.30, 0.92), COL_GOLD_BRIGHT, 2))
	_auto_orb.pressed.connect(func(): auto_toggled.emit())
	_auto_orb_lbl = Label.new()
	_auto_orb_lbl.text = "AUTO\n[B]"
	_auto_orb_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	_auto_orb_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_auto_orb_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	_style_clean_label(_auto_orb_lbl, 10, COL_TEXT)
	_auto_orb.add_child(_auto_orb_lbl)
	h.add_child(_auto_orb)

	# Orbe circular Pocao [Q]
	var pot_btn := _create_circular_medallion("Q", "Pocao de Cura [Q]", "res://assets/ui/skills/potion_hp_circle.png", 58)
	pot_btn.pressed.connect(func(): heal_clicked.emit())
	_potion_count_lbl = Label.new()
	_potion_count_lbl.text = "3"
	_potion_count_lbl.set_anchors_preset(Control.PRESET_BOTTOM_RIGHT)
	_potion_count_lbl.offset_left = -24
	_potion_count_lbl.offset_top = -20
	_potion_count_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	_style_clean_label(_potion_count_lbl, 11, Color(0.55, 1.0, 0.68))
	pot_btn.add_child(_potion_count_lbl)
	h.add_child(pot_btn)

	# 6 Medalhoes Circulares de Skills [1..6] (centrados e limpos!)
	_skill_buttons.clear()
	_skill_cd_labels.clear()
	_skill_cd_panels.clear()

	for i in range(6):
		var orb := _create_circular_medallion(
			str(i + 1),
			"%s [%d]" % [SKILL_NAMES[i], i + 1],
			"res://assets/ui/skills/skill_%d_circle.png" % i,
			64
		)
		var idx: int = i
		orb.pressed.connect(func(): skill_clicked.emit(idx))
		h.add_child(orb)
		_skill_buttons.append(orb)
		_skill_cd_panels.append(orb.get_meta("cd_panel"))
		_skill_cd_labels.append(orb.get_meta("cd_label"))


func _create_circular_medallion(hotkey: String, tooltip: String, tex_path: String, sz: int) -> Button:
	var btn := Button.new()
	btn.custom_minimum_size = Vector2(sz, sz)
	btn.tooltip_text = tooltip
	btn.add_theme_stylebox_override("normal", _make_circle_box(Color(0, 0, 0, 0), Color.TRANSPARENT, 0))
	btn.add_theme_stylebox_override("hover", _make_circle_box(Color(1, 0.92, 0.65, 0.14), COL_GOLD_BRIGHT, 2))
	btn.add_theme_stylebox_override("pressed", _make_circle_box(Color(1, 0.85, 0.40, 0.25), COL_GOLD_BRIGHT, 2))

	var icon := TextureRect.new()
	icon.set_anchors_preset(Control.PRESET_FULL_RECT)
	icon.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	icon.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	icon.mouse_filter = Control.MOUSE_FILTER_IGNORE
	if ResourceLoader.exists(tex_path):
		icon.texture = load(tex_path)
	btn.add_child(icon)

	# Mascara circular escura de Cooldown
	var cd_panel := Panel.new()
	cd_panel.set_anchors_preset(Control.PRESET_FULL_RECT)
	cd_panel.offset_left = 3; cd_panel.offset_top = 3; cd_panel.offset_right = -3; cd_panel.offset_bottom = -3
	cd_panel.add_theme_stylebox_override("panel", _make_circle_box(Color(0.03, 0.04, 0.07, 0.72), Color.TRANSPARENT, 0))
	cd_panel.mouse_filter = Control.MOUSE_FILTER_IGNORE
	cd_panel.visible = false
	btn.add_child(cd_panel)

	var cd_lbl := Label.new()
	cd_lbl.set_anchors_preset(Control.PRESET_FULL_RECT)
	cd_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	cd_lbl.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	cd_lbl.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_style_clean_label(cd_lbl, 16, Color.WHITE)
	btn.add_child(cd_lbl)

	# Pilula discreta da tecla na base do medalhao (igual ao "AUTO" do Avatara!)
	var hk := Label.new()
	hk.text = hotkey
	hk.set_anchors_preset(Control.PRESET_CENTER_BOTTOM)
	hk.offset_left = -14; hk.offset_right = 14
	hk.offset_top = -14; hk.offset_bottom = 4
	hk.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	hk.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_style_clean_label(hk, 11, COL_GOLD_BRIGHT)
	btn.add_child(hk)

	btn.set_meta("cd_panel", cd_panel)
	btn.set_meta("cd_label", cd_lbl)
	return btn


# =============================================================================
# 7. BARRA INFERIOR ULTRA-FINA (EXP + ACO SOMBRIO + ARMA)
# =============================================================================

func _build_bottom_status_strip() -> void:
	var strip := PanelContainer.new()
	strip.set_anchors_preset(Control.PRESET_BOTTOM_WIDE)
	strip.offset_top = -24
	strip.offset_bottom = -4
	var st := _make_glass_box(Color(0.03, 0.04, 0.06, 0.62), Color.TRANSPARENT, 0, 0)
	st.content_margin_left = 18; st.content_margin_right = 18; st.content_margin_top = 1; st.content_margin_bottom = 1
	strip.add_theme_stylebox_override("panel", st)
	add_child(strip)

	var h := HBoxContainer.new()
	strip.add_child(h)

	_status_left_lbl = Label.new()
	_status_left_lbl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_style_clean_label(_status_left_lbl, 11, COL_MUTED)
	h.add_child(_status_left_lbl)

	_status_right_lbl = Label.new()
	_status_right_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	_style_clean_label(_status_right_lbl, 11, COL_MUTED)
	h.add_child(_status_right_lbl)

	# Linha dourada ultra-fina de EXP na borda inferior (4px)
	_xp_bar = _make_slim_bar(Color(0.92, 0.74, 0.26), Color(0.04, 0.05, 0.07, 0.90), 4)
	_xp_bar.set_anchors_preset(Control.PRESET_BOTTOM_WIDE)
	_xp_bar.offset_top = -4
	_xp_bar.offset_bottom = 0
	_xp_bar.max_value = 100.0
	_xp_bar.value = 34.0
	add_child(_xp_bar)


# =============================================================================
# 8. MODAIS CLEAN [C] / [I] / [M]
# =============================================================================

func _build_modal_system() -> void:
	_modal_backdrop = ColorRect.new()
	_modal_backdrop.set_anchors_preset(Control.PRESET_FULL_RECT)
	_modal_backdrop.color = Color(0.01, 0.02, 0.04, 0.58)
	_modal_backdrop.visible = false
	add_child(_modal_backdrop)

	var center := CenterContainer.new()
	center.set_anchors_preset(Control.PRESET_FULL_RECT)
	_modal_backdrop.add_child(center)

	var panel := PanelContainer.new()
	panel.custom_minimum_size = Vector2(620, 420)
	panel.add_theme_stylebox_override("panel", _make_glass_box(Color(0.06, 0.07, 0.11, 0.92), Color(0.88, 0.74, 0.38, 0.65), 1, 8))
	center.add_child(panel)

	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 10)
	panel.add_child(v)

	var header := HBoxContainer.new()
	v.add_child(header)

	_modal_title_lbl = Label.new()
	_modal_title_lbl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_style_clean_label(_modal_title_lbl, 17, COL_GOLD_BRIGHT)
	header.add_child(_modal_title_lbl)

	var close_btn := _make_ghost_button("X", Vector2(32, 28))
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
		var st_panel := PanelContainer.new()
		st_panel.add_theme_stylebox_override("panel", _make_glass_box(Color(0.08, 0.10, 0.16, 0.90), Color(0.88, 0.74, 0.38, 0.45), 1, 5))
		var st_lbl := Label.new()
		st_lbl.text = "STATUS BASE:  " + _status_summary
		st_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
		_style_clean_label(st_lbl, 13, Color(0.55, 0.95, 1.0))
		st_panel.add_child(st_lbl)
		_modal_content.add_child(st_panel)

		var rows := [
			["GUERREIRO", "Espada Runica e armadura pesada de linha de frente.", "/classe guerreiro"],
			["ARCANISTA", "Cajado Arcano e magias de area de alto impacto.", "/classe arcanista"],
			["MINERADOR", "Bonus de extracao de Aco Sombrio na Mina.", "/classe minerador"],
			["FERREIRO", "Forja armas raras e realiza refino na Vila.", "/classe ferreiro"],
			["FERREIRO LENDARIO", "Armadura dourada e armas miticas negociaveis.", "/classe lendario"],
		]
		for r in rows:
			var card := PanelContainer.new()
			card.add_theme_stylebox_override("panel", _make_glass_box(Color(0.08, 0.10, 0.15, 0.85), Color(1.0, 1.0, 1.0, 0.12), 1, 5))
			var h := HBoxContainer.new()
			card.add_child(h)
			var txt_v := VBoxContainer.new()
			txt_v.size_flags_horizontal = Control.SIZE_EXPAND_FILL
			var t1 := Label.new(); t1.text = r[0]; _style_clean_label(t1, 14, COL_GOLD_BRIGHT)
			var t2 := Label.new(); t2.text = r[1]; _style_clean_label(t2, 12, COL_MUTED)
			txt_v.add_child(t1); txt_v.add_child(t2)
			h.add_child(txt_v)
			var btn := _make_ghost_button("ESCOLHER", Vector2(110, 34))
			var cmd: String = r[2]
			btn.pressed.connect(func(): slash_command_requested.emit(cmd))
			h.add_child(btn)
			_modal_content.add_child(card)

	elif _active_modal == "FORGE":
		var info := PanelContainer.new()
		info.add_theme_stylebox_override("panel", _make_glass_box(Color(0.08, 0.10, 0.15, 0.85), Color(0.88, 0.74, 0.38, 0.4), 1, 5))
		var iv := VBoxContainer.new()
		var l1 := Label.new(); l1.text = "ARMA EQUIPADA: " + _equipped_text; _style_clean_label(l1, 13, COL_GOLD_BRIGHT)
		var l2 := Label.new(); l2.text = "MOCHILA: " + _stashed_text; _style_clean_label(l2, 13, Color(0.68, 0.94, 1.0))
		iv.add_child(l1); iv.add_child(l2)
		info.add_child(iv)
		_modal_content.add_child(info)

		var act_h := HBoxContainer.new()
		act_h.add_theme_constant_override("separation", 10)
		var b_forge := _make_ghost_button("FORJAR ARMA (8 ACO)", Vector2(280, 40))
		b_forge.pressed.connect(func(): slash_command_requested.emit("/forjar"))
		var b_equip := _make_ghost_button("EQUIPAR DA MOCHILA", Vector2(280, 40))
		b_equip.pressed.connect(func(): slash_command_requested.emit("/equipar"))
		act_h.add_child(b_forge); act_h.add_child(b_equip)
		_modal_content.add_child(act_h)

		var eff_lv: int = maxi(int(_last_prog.get("combat_level", 1)), int(_last_prog.get("mining_level", 1)))
		var gate_lbl := Label.new()
		gate_lbl.text = "Mercado liberado (Nv.%d >= Nv.%d)" % [eff_lv, _min_sell_level] if eff_lv >= _min_sell_level else "Venda no Mercado exige Nivel %d+ (Atual: %d)" % [_min_sell_level, eff_lv]
		_style_clean_label(gate_lbl, 12, Color(0.45, 1.0, 0.58) if eff_lv >= _min_sell_level else Color(1.0, 0.48, 0.36))
		_modal_content.add_child(gate_lbl)

		var sell_h := HBoxContainer.new()
		sell_h.add_theme_constant_override("separation", 8)
		var b_minus := _make_ghost_button("-5", Vector2(52, 36))
		b_minus.pressed.connect(func(): _sell_price = maxi(5, _sell_price - 5); _rebuild_modal_body())
		var p_lbl := Label.new(); p_lbl.text = " %d ACO " % _sell_price; _style_clean_label(p_lbl, 14, COL_GOLD_BRIGHT)
		var b_plus := _make_ghost_button("+5", Vector2(52, 36))
		b_plus.pressed.connect(func(): _sell_price = mini(500, _sell_price + 5); _rebuild_modal_body())
		var b_sell := _make_ghost_button("ANUNCIAR POR %d ACO" % _sell_price, Vector2(280, 36))
		b_sell.pressed.connect(func(): slash_command_requested.emit("/vender %d" % _sell_price))
		sell_h.add_child(b_minus); sell_h.add_child(p_lbl); sell_h.add_child(b_plus); sell_h.add_child(b_sell)
		_modal_content.add_child(sell_h)

	elif _active_modal == "MARKET":
		var ref_btn := _make_ghost_button("ATUALIZAR ANUNCIOS", Vector2(190, 32))
		ref_btn.pressed.connect(func(): slash_command_requested.emit("/mercado"))
		_modal_content.add_child(ref_btn)

		if _market_items.is_empty():
			var empty := Label.new()
			empty.text = "Nenhum item listado no momento.\nJogadores Nv.%d+ podem anunciar armas em [I] Forja." % _min_sell_level
			_style_clean_label(empty, 13, COL_MUTED)
			_modal_content.add_child(empty)
		else:
			for it in _market_items:
				var row := PanelContainer.new()
				row.add_theme_stylebox_override("panel", _make_glass_box(Color(0.08, 0.10, 0.15, 0.85), Color(1.0, 1.0, 1.0, 0.12), 1, 5))
				var h := HBoxContainer.new()
				row.add_child(h)
				var lbl := Label.new()
				lbl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
				lbl.text = "#%d [%s] %s (+%d ATK)  |  %d Aco  |  Vend: %s" % [it["id"], it["rarity"], it["name"], it["atk"], it["price"], it["seller"]]
				_style_clean_label(lbl, 12, COL_GOLD_BRIGHT)
				h.add_child(lbl)
				var buy := _make_ghost_button("COMPRAR", Vector2(104, 32))
				var lid: int = it["id"]
				buy.pressed.connect(func(): slash_command_requested.emit("/comprar %d" % lid))
				h.add_child(buy)
				_modal_content.add_child(row)


# =============================================================================
# 9. TELA DE LOGIN CLEAN
# =============================================================================

func _build_login_overlay() -> void:
	_login_overlay = ColorRect.new()
	_login_overlay.set_anchors_preset(Control.PRESET_FULL_RECT)
	_login_overlay.color = Color(0.02, 0.03, 0.05, 0.56)
	add_child(_login_overlay)

	var center := CenterContainer.new()
	center.set_anchors_preset(Control.PRESET_FULL_RECT)
	_login_overlay.add_child(center)

	var panel := PanelContainer.new()
	panel.custom_minimum_size = Vector2(410, 340)
	panel.add_theme_stylebox_override("panel", _make_glass_box(Color(0.05, 0.06, 0.10, 0.90), Color(0.88, 0.74, 0.38, 0.65), 1, 8))
	center.add_child(panel)

	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 12)
	panel.add_child(v)

	var title := Label.new()
	title.text = "CHRONICLES OF DARKSTEEL"
	title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_style_clean_label(title, 20, COL_GOLD_BRIGHT)
	v.add_child(title)

	var sub := Label.new()
	sub.text = "MMORPG 3D Autoritativo  •  Estilo Avatara / MIR4"
	sub.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_style_clean_label(sub, 12, COL_MUTED)
	v.add_child(sub)

	_name_edit = LineEdit.new()
	_name_edit.text = "Paladino"
	_name_edit.placeholder_text = "Nome do Personagem"
	v.add_child(_name_edit)

	_host_edit = LineEdit.new()
	_host_edit.text = "127.0.0.1:7777"
	_host_edit.placeholder_text = "Servidor (127.0.0.1:7777)"
	v.add_child(_host_edit)

	var btn_enter := _make_ghost_button("ENTRAR NO MUNDO (ONLINE)", Vector2(0, 42))
	btn_enter.pressed.connect(func():
		var parts := _host_edit.text.strip_edges().split(":")
		var h: String = parts[0] if parts.size() >= 1 and not parts[0].is_empty() else "127.0.0.1"
		var p: int = int(parts[1]) if parts.size() >= 2 else 7777
		_login_status_lbl.text = "Conectando em %s:%d..." % [h, p]
		login_requested.emit(h, p, _name_edit.text.strip_edges())
	)
	v.add_child(btn_enter)

	var btn_off := _make_ghost_button("PREVIEW OFFLINE (TESTAR SKILLS & MAPA)", Vector2(0, 36))
	btn_off.pressed.connect(func():
		hide_login_overlay()
		offline_requested.emit(_name_edit.text.strip_edges())
	)
	v.add_child(btn_off)

	_login_status_lbl = Label.new()
	_login_status_lbl.text = "Inicie .\\gradlew.bat :mmo-server:run para jogar online."
	_login_status_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_login_status_lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_style_clean_label(_login_status_lbl, 11, COL_MUTED)
	v.add_child(_login_status_lbl)


# =============================================================================
# PARSERS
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
