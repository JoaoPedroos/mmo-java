class_name MmoNetClient
extends Node

## Cliente TCP binario 100% compativel byte-a-byte com com.mmo.shared.protocol.PacketCodec (Big-Endian).
## Frame: [4 bytes bodyLength (int32 BE)] [1 byte opcode] [payload...]

const PROTOCOL_VERSION: int = 1
const MAX_PACKET_SIZE: int = 4096

# Opcodes identicos a PacketType.java
const OP_HANDSHAKE: int = 0x01
const OP_MOVE_REQUEST: int = 0x02
const OP_ENTITY_POSITION: int = 0x03
const OP_CHAT_MESSAGE: int = 0x04
const OP_LOGIN_SUCCESS: int = 0x05
const OP_ENTITY_SPAWN: int = 0x10
const OP_ENTITY_DESPAWN: int = 0x11
const OP_ATTACK_REQUEST: int = 0x20
const OP_ENTITY_VITALS: int = 0x21
const OP_COMBAT_HIT: int = 0x22
const OP_INTERACT_REQUEST: int = 0x23
const OP_PLAYER_PROGRESSION: int = 0x24

# EntityType.java
const TYPE_PLAYER: int = 0x01
const TYPE_MONSTER: int = 0x02
const TYPE_NPC: int = 0x03
const TYPE_RESOURCE_NODE: int = 0x04

signal connected_to_server()
signal disconnected_from_server(reason: String)
signal login_success(player_id: String, spawn_pos: Vector3, spawn_yaw: float, server_tick: int)
signal entity_spawned(entity_id: String, entity_type: int, display_name: String, pos: Vector3, yaw: float, state: int)
signal entity_despawned(entity_id: String)
signal entity_position_updated(entity_id: String, pos: Vector3, yaw: float)
signal entity_vitals_updated(entity_id: String, current_hp: int, max_hp: int)
signal combat_hit_received(attacker_id: String, target_id: String, skill_id: int, damage: int, remaining_hp: int)
signal chat_message_received(sender: String, message: String)
signal player_progression_updated(prog: Dictionary)

var _peer: StreamPeerTCP = StreamPeerTCP.new()
var _connected: bool = false
var _handshake_sent: bool = false
var _pending_name: String = "Heroi"
var _rx_buffer: PackedByteArray = PackedByteArray()


func connect_to_server(host: String, port: int, player_name: String) -> Error:
	disconnect_from_server()
	_pending_name = player_name.strip_edges()
	if _pending_name.is_empty():
		_pending_name = "Heroi"
	_rx_buffer.clear()
	_handshake_sent = false
	_connected = false
	var err := _peer.connect_to_host(host, port)
	if err != OK:
		disconnected_from_server.emit("Nao foi possivel iniciar conexao TCP (%d)." % err)
	return err


func disconnect_from_server() -> void:
	if _peer.get_status() != StreamPeerTCP.STATUS_NONE:
		_peer.disconnect_from_host()
	_connected = false
	_handshake_sent = false
	_rx_buffer.clear()


func is_server_connected() -> bool:
	return _connected and _peer.get_status() == StreamPeerTCP.STATUS_CONNECTED


func _process(_delta: float) -> void:
	var status := _peer.get_status()
	if status == StreamPeerTCP.STATUS_NONE:
		return

	_peer.poll()
	status = _peer.get_status()

	if status == StreamPeerTCP.STATUS_CONNECTED:
		if not _connected:
			_connected = true
			_peer.set_no_delay(true)
			connected_to_server.emit()
		if not _handshake_sent:
			_handshake_sent = true
			send_handshake(_pending_name)
		_read_incoming_packets()
	elif status == StreamPeerTCP.STATUS_ERROR:
		var was_conn := _connected
		disconnect_from_server()
		disconnected_from_server.emit("Conexao perdida com o servidor." if was_conn else "Servidor offline ou recusou conexao.")


func _read_incoming_packets() -> void:
	var avail := _peer.get_available_bytes()
	if avail > 0:
		var res := _peer.get_partial_data(avail)
		if res[0] == OK:
			var chunk: PackedByteArray = res[1]
			if chunk.size() > 0:
				_rx_buffer.append_array(chunk)

	while _rx_buffer.size() >= 4:
		var header := StreamPeerBuffer.new()
		header.big_endian = true
		header.data_array = _rx_buffer.slice(0, 4)
		var body_len := header.get_32()
		if body_len < 1 or body_len > MAX_PACKET_SIZE:
			disconnect_from_server()
			disconnected_from_server.emit("Frame invalido recebido do servidor (len=%d)." % body_len)
			return
		if _rx_buffer.size() < 4 + body_len:
			return

		var body := _rx_buffer.slice(4, 4 + body_len)
		_rx_buffer = _rx_buffer.slice(4 + body_len)
		_decode_body(body)


func _decode_body(body: PackedByteArray) -> void:
	var buf := StreamPeerBuffer.new()
	buf.big_endian = true
	buf.data_array = body
	var opcode := buf.get_u8()

	match opcode:
		OP_LOGIN_SUCCESS:
			var player_id := _read_uuid(buf)
			var sx := buf.get_float()
			var sy := buf.get_float()
			var sz := buf.get_float()
			var yaw := buf.get_float()
			var tick := buf.get_64()
			login_success.emit(player_id, Vector3(sx, sy, sz), yaw, tick)

		OP_ENTITY_SPAWN:
			var entity_id := _read_uuid(buf)
			var etype := buf.get_u8()
			var ename := _read_utf8_string(buf)
			var x := buf.get_float()
			var y := buf.get_float()
			var z := buf.get_float()
			var yaw := buf.get_float()
			var estate := buf.get_u8()
			entity_spawned.emit(entity_id, etype, ename, Vector3(x, y, z), yaw, estate)

		OP_ENTITY_DESPAWN:
			var entity_id := _read_uuid(buf)
			entity_despawned.emit(entity_id)

		OP_ENTITY_POSITION:
			var entity_id := _read_uuid(buf)
			var x := buf.get_float()
			var y := buf.get_float()
			var z := buf.get_float()
			var yaw := buf.get_float()
			entity_position_updated.emit(entity_id, Vector3(x, y, z), yaw)

		OP_ENTITY_VITALS:
			var entity_id := _read_uuid(buf)
			var cur_hp := buf.get_32()
			var max_hp := buf.get_32()
			entity_vitals_updated.emit(entity_id, cur_hp, max_hp)

		OP_COMBAT_HIT:
			var attacker_id := _read_uuid(buf)
			var target_id := _read_uuid(buf)
			var skill_id := buf.get_16()
			var damage := buf.get_32()
			var rem_hp := buf.get_32()
			combat_hit_received.emit(attacker_id, target_id, skill_id, damage, rem_hp)

		OP_CHAT_MESSAGE:
			var sender := _read_utf8_string(buf)
			var msg := _read_utf8_string(buf)
			chat_message_received.emit(sender, msg)

		OP_PLAYER_PROGRESSION:
			var prog := {
				"combat_level": buf.get_32(),
				"combat_kills": buf.get_32(),
				"mining_level": buf.get_32(),
				"mining_count": buf.get_32(),
				"ore_balance": buf.get_32(),
				"weapon_refine": buf.get_32(),
				"total_atk": buf.get_32(),
				"skills": []
			}
			var count := buf.get_u8()
			var skills: Array[int] = []
			for i in range(count):
				skills.append(buf.get_16())
			prog["skills"] = skills
			player_progression_updated.emit(prog)


# =============================================================================
# Envio de Pacotes (Client -> Server)
# =============================================================================

func send_handshake(client_name: String) -> void:
	var payload := StreamPeerBuffer.new()
	payload.big_endian = true
	payload.put_u8(OP_HANDSHAKE)
	payload.put_32(PROTOCOL_VERSION)
	_write_utf8_string(payload, client_name)
	_send_frame(payload.data_array)


func send_move_request(target: Vector3) -> void:
	if not is_server_connected():
		return
	var payload := StreamPeerBuffer.new()
	payload.big_endian = true
	payload.put_u8(OP_MOVE_REQUEST)
	payload.put_float(target.x)
	payload.put_float(target.y)
	payload.put_float(target.z)
	_send_frame(payload.data_array)


func send_attack_request(target_uuid: String, skill_id: int) -> void:
	if not is_server_connected() or target_uuid.is_empty():
		return
	var payload := StreamPeerBuffer.new()
	payload.big_endian = true
	payload.put_u8(OP_ATTACK_REQUEST)
	_write_uuid(payload, target_uuid)
	payload.put_16(skill_id)
	_send_frame(payload.data_array)


func send_interact_request(target_uuid: String) -> void:
	if not is_server_connected() or target_uuid.is_empty():
		return
	var payload := StreamPeerBuffer.new()
	payload.big_endian = true
	payload.put_u8(OP_INTERACT_REQUEST)
	_write_uuid(payload, target_uuid)
	_send_frame(payload.data_array)


func send_chat_message(sender: String, message: String) -> void:
	if not is_server_connected() or message.strip_edges().is_empty():
		return
	var payload := StreamPeerBuffer.new()
	payload.big_endian = true
	payload.put_u8(OP_CHAT_MESSAGE)
	_write_utf8_string(payload, sender)
	_write_utf8_string(payload, message)
	_send_frame(payload.data_array)


func _send_frame(body: PackedByteArray) -> void:
	if body.is_empty() or body.size() > MAX_PACKET_SIZE:
		return
	var frame := StreamPeerBuffer.new()
	frame.big_endian = true
	frame.put_32(body.size())
	frame.put_data(body)
	_peer.put_data(frame.data_array)


# =============================================================================
# Helpers de Serializacao Big-Endian (UUID 16B & UTF-8 String com prefixo uint16)
# =============================================================================

static func _read_utf8_string(buf: StreamPeerBuffer) -> String:
	var length := buf.get_u16()
	if length <= 0:
		return ""
	var res := buf.get_data(length)
	if res[0] != OK:
		return ""
	var raw: PackedByteArray = res[1]
	return raw.get_string_from_utf8()


static func _write_utf8_string(buf: StreamPeerBuffer, text: String) -> void:
	var raw := text.to_utf8_buffer()
	buf.put_u16(raw.size())
	buf.put_data(raw)


static func _read_uuid(buf: StreamPeerBuffer) -> String:
	var res := buf.get_data(16)
	if res[0] != OK:
		return ""
	var b: PackedByteArray = res[1]
	var hex := b.hex_encode()
	return "%s-%s-%s-%s-%s" % [
		hex.substr(0, 8),
		hex.substr(8, 4),
		hex.substr(12, 4),
		hex.substr(16, 4),
		hex.substr(20, 12)
	]


static func _write_uuid(buf: StreamPeerBuffer, uuid_str: String) -> void:
	var clean := uuid_str.replace("-", "").to_lower()
	if clean.length() != 32:
		for i in range(16):
			buf.put_u8(0)
		return
	var raw := clean.hex_decode()
	buf.put_data(raw)
