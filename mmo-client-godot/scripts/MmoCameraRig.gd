class_name MmoCameraRig
extends Node3D

## Camera 3a pessoa estilo Lineage 2 / Shaiya / Avatara com 3 presets alternaveis (tecla V):
## - LINEAGE_3D   : camera classica de MMORPG atras do ombro com giro livre 360 (padrao)
## - AVATARA_25D  : perspectiva isometrica elevada 42 graus estilo Avatara / Lost Ark
## - TACTICAL_TOP : camera tatica alta

enum Mode { LINEAGE_3D, AVATARA_25D, TACTICAL_TOP }

var mode: Mode = Mode.LINEAGE_3D
var yaw: float = 0.0
var pitch: float = deg_to_rad(22.0)
var distance: float = 8.5
var target_pos: Vector3 = Vector3(0.0, 1.35, 0.0)

var _desired_pitch: float = deg_to_rad(22.0)
var _desired_distance: float = 8.5
var _desired_fov: float = 56.0
var _right_dragging: bool = false

var camera: Camera3D


func _ready() -> void:
	camera = Camera3D.new()
	camera.name = "MainCamera"
	camera.fov = _desired_fov
	camera.near = 0.1
	camera.far = 260.0
	add_child(camera)
	_apply_camera_transform(1.0)


func set_follow_target(world_pos: Vector3) -> void:
	target_pos = Vector3(world_pos.x, world_pos.y + 1.35, world_pos.z)


func cycle_mode() -> Mode:
	match mode:
		Mode.LINEAGE_3D:
			mode = Mode.AVATARA_25D
			_desired_pitch = deg_to_rad(42.0)
			_desired_distance = 14.0
			_desired_fov = 40.0
		Mode.AVATARA_25D:
			mode = Mode.TACTICAL_TOP
			_desired_pitch = deg_to_rad(60.0)
			_desired_distance = 17.5
			_desired_fov = 42.0
		Mode.TACTICAL_TOP:
			mode = Mode.LINEAGE_3D
			_desired_pitch = deg_to_rad(22.0)
			_desired_distance = 8.5
			_desired_fov = 56.0
	return mode


func mode_label() -> String:
	match mode:
		Mode.LINEAGE_3D: return "LINEAGE 3D"
		Mode.AVATARA_25D: return "AVATARA 2.5D"
		Mode.TACTICAL_TOP: return "TATICA"
	return "3D"


func handle_mouse_input(event: InputEvent) -> void:
	if event is InputEventMouseButton:
		var mb: InputEventMouseButton = event
		if mb.button_index == MOUSE_BUTTON_RIGHT:
			_right_dragging = mb.pressed
		elif mb.pressed and mb.button_index == MOUSE_BUTTON_WHEEL_UP:
			_desired_distance = clampf(_desired_distance - 1.1, 3.8, 24.0)
		elif mb.pressed and mb.button_index == MOUSE_BUTTON_WHEEL_DOWN:
			_desired_distance = clampf(_desired_distance + 1.1, 3.8, 24.0)
	elif event is InputEventMouseMotion and _right_dragging:
		var mm: InputEventMouseMotion = event
		yaw -= mm.relative.x * 0.0055
		_desired_pitch = clampf(_desired_pitch + mm.relative.y * 0.0055, deg_to_rad(8.0), deg_to_rad(78.0))


var _shake_timer: float = 0.0
var _shake_duration: float = 0.0
var _shake_intensity: float = 0.0


func shake(intensity: float, duration: float) -> void:
	_shake_intensity = maxf(_shake_intensity, intensity)
	_shake_duration = maxf(0.05, duration)
	_shake_timer = maxf(_shake_timer, duration)


func _process(delta: float) -> void:
	if _shake_timer > 0.0:
		_shake_timer = maxf(0.0, _shake_timer - delta)
		if _shake_timer <= 0.0:
			_shake_intensity = 0.0
	_apply_camera_transform(delta)


func _apply_camera_transform(delta: float) -> void:
	var alpha := clampf(delta * 10.0, 0.0, 1.0)
	pitch = lerpf(pitch, _desired_pitch, alpha)
	distance = lerpf(distance, _desired_distance, alpha)
	camera.fov = lerpf(camera.fov, _desired_fov, alpha)

	var horiz := distance * cos(pitch)
	var vert := distance * sin(pitch)
	var cam_pos := Vector3(
		target_pos.x + horiz * sin(yaw),
		target_pos.y + vert,
		target_pos.z + horiz * cos(yaw)
	)
	var look_target := target_pos
	if _shake_timer > 0.0 and _shake_duration > 0.0:
		var decay: float = _shake_timer / _shake_duration
		var off := Vector3(
			randf_range(-1.0, 1.0),
			randf_range(-1.0, 1.0),
			randf_range(-1.0, 1.0)
		) * (_shake_intensity * decay)
		cam_pos += off
		look_target += off * 0.5
	camera.global_position = cam_pos
	camera.look_at(look_target, Vector3.UP)


func get_forward_xz() -> Vector3:
	return Vector3(-sin(yaw), 0.0, -cos(yaw)).normalized()


func get_right_xz() -> Vector3:
	return Vector3(cos(yaw), 0.0, -sin(yaw)).normalized()


func raycast_ground(screen_pos: Vector2) -> Variant:
	var origin := camera.project_ray_origin(screen_pos)
	var dir := camera.project_ray_normal(screen_pos)
	if absf(dir.y) < 0.0001:
		return null
	var t := (0.0 - origin.y) / dir.y
	if t <= 0.0:
		return null
	var hit := origin + dir * t
	return Vector3(clampf(hit.x, -39.5, 39.5), 0.0, clampf(hit.z, -39.5, 39.5))
