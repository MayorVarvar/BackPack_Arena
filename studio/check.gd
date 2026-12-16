extends SceneTree

var stage
var failed := false

func _initialize() -> void:
    run_checks.call_deferred()

func check(ok: bool, condition: String) -> void:
    if not ok:
        push_error(condition)
        failed = true

func press(key: Key) -> void:
    var evt := InputEventKey.new()
    evt.keycode = key
    evt.pressed = true
    stage._unhandled_input(evt)

func run_checks() -> void:
    stage = load("res://studio.tscn").instantiate()
    root.add_child(stage)
    check(stage.roots.size() == 4, "Не хватает героев в стартовом ряду")
    for p in 3:
        for i in [KEY_1, KEY_2, KEY_3, KEY_4]:
            press(i)
            check(stage.roots.size() == 1, "Не удалось показать героя")
            if stage.roots.size() != 1:
                continue
            var model: MeshInstance3D = stage.roots[0].get_child(0)
            var bounds := model.get_aabb()
            check(absf(bounds.position.y) <= 0.1, "Ноги не стоят на полу: " + model.name)
            check(bounds.size.y >= 28.0 and bounds.size.y < 48.0, "Рост: " + model.name)
            check(model.mesh.surface_get_arrays(0)[Mesh.ARRAY_VERTEX].size() > 200, "Пустая сетка")
            check(model.mesh.surface_get_material(0).albedo_texture != null, "Нет атласа")
            print(model.name, " ", bounds)
            await process_frame
        press(KEY_0)
        check(stage.roots.size() == 4, "Не хватает героев в ряду")
        press(KEY_SPACE)
        await process_frame
    press(KEY_R)
    check(stage.roots.size() == 4, "Обновление файлов")
    print("FAILED" if failed else "OK: 4 героя, 3 позы, переключение и перезагрузка")
    quit(1 if failed else 0)
