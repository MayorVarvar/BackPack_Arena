extends RefCounted

# Вершины идут по часовой стрелке, начиная с левого верхнего угла видимой грани.
# Единичные координаты позволяют одинаково обрабатывать все размеры кубоидов.
const QUADS := {
    "south": [[0,1,1],[1,1,1],[1,0,1],[0,0,1]],
    "north": [[1,1,0],[0,1,0],[0,0,0],[1,0,0]],
    "east": [[1,1,1],[1,1,0],[1,0,0],[1,0,1]],
    "west": [[0,1,0],[0,1,1],[0,0,1],[0,0,0]],
    "up": [[0,1,0],[1,1,0],[1,1,1],[0,1,1]],
    "down": [[0,0,1],[1,0,1],[1,0,0],[0,0,0]],
}
const NORMALS := {
    "south": Vector3.BACK, "north": Vector3.FORWARD,
    "east": Vector3.RIGHT, "west": Vector3.LEFT,
    "up": Vector3.UP, "down": Vector3.DOWN,
}
const AXES := {"x": Vector3.RIGHT, "y": Vector3.UP, "z": Vector3.BACK}
const CENTER := Vector3(8, -12, 8)

static func xyz(a: Array) -> Vector3:
    return Vector3(a[0], a[1], a[2])

static func load_item(root: String, id: String) -> MeshInstance3D:
    var file := root.path_join("models/item/model_" + id + ".json")
    if not FileAccess.file_exists(file):
        push_error("Нет модели " + file)
        return null
    var data = JSON.parse_string(FileAccess.get_file_as_string(file))
    if not data is Dictionary or not data.has("elements"):
        push_error("Ошибка JSON модели " + file)
        return null
    var default_id := id.trim_suffix("_cast").trim_suffix("_strike")
    var key: String = data.get("textures", {}).get("0", "item/model_" + default_id)
    var path := root.path_join("textures/" + key.get_slice(":", key.count(":")) + ".png")
    var image := Image.load_from_file(path)
    if image == null or image.is_empty():
        push_error("Нет текстуры " + path)
        return null
    var mat := StandardMaterial3D.new()
    mat.albedo_texture = ImageTexture.create_from_image(image)
    mat.texture_filter = BaseMaterial3D.TEXTURE_FILTER_NEAREST
    mat.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA_SCISSOR
    mat.alpha_scissor_threshold = 0.4
    mat.roughness = 0.95
    mat.metallic_specular = 0.1
    var shape := SurfaceTool.new()
    shape.begin(Mesh.PRIMITIVE_TRIANGLES)
    shape.set_material(mat)
    for block in data.elements:
        var start := xyz(block.from)
        var span := xyz(block.to) - start
        var transform := Transform3D.IDENTITY
        var normal_basis := Basis.IDENTITY
        if block.has("rotation"):
            var rot: Dictionary = block.rotation
            var pivot := xyz(rot.origin)
            var axis: Vector3 = AXES[rot.axis]
            var angle := deg_to_rad(float(rot.angle))
            normal_basis = Basis(axis, angle)
            var basis := normal_basis
            if rot.get("rescale", false):
                var factor := 1.0 / cos(angle)
                basis = basis.scaled(axis + (Vector3.ONE - axis) * factor)
            transform = Transform3D(basis, pivot - basis * pivot)
        for side in block.faces:
            var face: Dictionary = block.faces[side]
            var uv: Array = face.get("uv", [0,0,16,16])
            var turn := roundi(float(face.get("rotation", 0))/90.0)
            var uv_corners := [
                Vector2(uv[0], uv[1]), Vector2(uv[2], uv[1]),
                Vector2(uv[2], uv[3]), Vector2(uv[0], uv[3])]
            var normal: Vector3 = normal_basis * NORMALS[side]
            for i in [0,1,2,0,2,3]:
                var corner := xyz(QUADS[side][i])
                shape.set_normal(normal)
                shape.set_uv(uv_corners[posmod(i-turn, 4)] / 16.0)
                shape.add_vertex(transform * (start + corner * span) - CENTER)
    shape.index()
    var instance := MeshInstance3D.new()
    instance.name = id
    instance.mesh = shape.commit()
    return instance
