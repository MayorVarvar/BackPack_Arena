extends Node3D
const MaterialModel := preload("res://mc_model.gd")
const HEROES := ["bastion", "elma", "bortnik", "silva"]
const POSES := ["", "_strike", "_cast"]
const HERO_TITLES := ["Бастион", "Эльма", "Бортник", "Сильва"]
const POSE_TITLES := ["Стойка", "Выпад", "Способность"]

@export var assets_path: String = "../backpack-arena/resourcepack/assets/backpackarena"
@export_range(-65.0,65.0) var angle_degrees := 28.0
@export_range(5.0,40.0) var pitch_degrees := 11.0
var camera := Camera3D.new()
var roots: Array[Node3D] = []
var same_hero := false
var hero := -1
var pose := 0
var status: Label
var zoom := 1.0
var yaw := 0.0
var studio_root: String
var backdrop := MeshInstance3D.new()

func _ready() -> void:
    studio_root = OS.get_environment("BA_ASSETS")
    if studio_root.is_empty():
        studio_root = assets_path if assets_path.is_absolute_path() else ProjectSettings.globalize_path("res://").path_join(assets_path).simplify_path()
        if not FileAccess.file_exists(studio_root.path_join("models/item/model_bastion.json")):
            studio_root = ProjectSettings.globalize_path("res://assets")
    setup_studio()
    if OS.has_environment("BA_YAW"):
        angle_degrees = OS.get_environment("BA_YAW").to_float()
    var args := OS.get_cmdline_user_args()
    if args.size() > 1 and args[0] == "--render":
        var names := args.slice(2)
        get_window().content_scale_size = get_window().size
        if names.is_empty():
            names = PackedStringArray(HEROES)
        if not show_lineup(names):
            get_tree().quit(1)
            return
        for frame in 4:
            await RenderingServer.frame_post_draw
        var image := get_viewport().get_texture().get_image()
        if image.save_png(args[1]) != OK:
            get_tree().quit(1)
            return
        print(args[1], " ", image.get_size())
        get_tree().quit()
        return
    var overlay := CanvasLayer.new()
    add_child(overlay)
    status = Label.new()
    overlay.add_child(status)
    status.position = Vector2(26, 18)
    status.add_theme_color_override("font_color", Color("f5dab0"))
    status.add_theme_font_size_override("font_size", 20)
    update_interactive()

func setup_studio() -> void:
    var env := Environment.new()
    env.background_mode = Environment.BG_COLOR
    env.background_color = Color("252d3b")
    env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
    env.ambient_light_color = Color("dbe7ff")
    env.ambient_light_energy = 0.35
    camera.environment = env
    camera.projection = Camera3D.PROJECTION_ORTHOGONAL
    camera.near = 0.1
    camera.far = 380
    add_child(camera)
    lamp(Vector3(-0.67,1.3,1), Color("fff4df"), 0.52, true)
    lamp(Vector3(0.7,0.28,1), Color("c1dcff"), 0.26, false)
    lamp(Vector3(0.6,0.7,-1.2), Color("ffe6be"), 0.64, false)
    # Один и тот же студийный фон служит полом и принимает тени.
    var plane := PlaneMesh.new()
    plane.size = Vector2(700, 700)
    backdrop.mesh = plane
    var floor_mat := ShaderMaterial.new()
    var shader := Shader.new()
    shader.code = """
shader_type spatial;
render_mode diffuse_lambert, specular_disabled;
uniform float span = 70.0;
varying vec3 world;
void vertex() { world = (MODEL_MATRIX * vec4(VERTEX, 1.0)).xyz; }
void fragment() {
    float depth = smoothstep(-160.0, 0.0, world.z);
    float edges = smoothstep(0.0, 1.5, abs(world.x)/span);
    vec3 surface = mix(vec3(0.065,0.103,0.153), vec3(0.168,0.222,0.288), depth);
    surface *= 1.0-0.44*smoothstep(0.0,50.0,world.z);
    ALBEDO = surface*(1.0-0.46*edges);
    ROUGHNESS = 1.0;
}"""
    floor_mat.shader = shader
    backdrop.material_override = floor_mat
    backdrop.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
    add_child(backdrop)

func lamp(direction: Vector3, color: Color, energy: float, shadows: bool) -> void:
    var light := DirectionalLight3D.new()
    light.light_color = color
    light.light_energy = energy
    light.shadow_enabled = shadows
    light.shadow_opacity = 0.76
    light.directional_shadow_mode = DirectionalLight3D.SHADOW_ORTHOGONAL
    light.directional_shadow_max_distance = 230
    light.shadow_blur = 2.4
    add_child(light)
    light.look_at(-direction)

func shadow() -> MeshInstance3D:
    var disk := MeshInstance3D.new()
    var plane := PlaneMesh.new()
    plane.size = Vector2(31,20)
    disk.mesh = plane
    disk.position.y = 0.027
    disk.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
    var sm := ShaderMaterial.new()
    var shader := Shader.new()
    shader.code = """
shader_type spatial;
render_mode unshaded;
void fragment() {
    vec2 d = UV*2.0-1.0;
    ALBEDO=vec3(0.0015,0.002,0.005);
    ALPHA = 0.56 * (1.0-smoothstep(0.06,0.96,dot(d,d)));
}"""
    sm.shader = shader
    disk.material_override = sm
    return disk

func show_lineup(names: PackedStringArray) -> bool:
    for old in roots:
        old.queue_free()
    roots.clear()
    var count := names.size()
    same_hero = count == 1 or names[0].get_slice("_", 0) == names[-1].get_slice("_", 0)
    for i in count:
        var mesh := MaterialModel.load_item(studio_root, names[i])
        if mesh == null:
            return false
        var node := Node3D.new()
        roots.append(node)
        add_child(node)
        node.add_child(mesh)
        node.set_meta("vertices", mesh.mesh.surface_get_arrays(0)[Mesh.ARRAY_VERTEX])
        node.add_child(shadow())
    place()
    return true

func place() -> void:
    var count := roots.size()
    if count < 1:
        return
    var pitch := deg_to_rad(pitch_degrees)
    var max_h := 0.0
    var edge := 0.0
    var gap := 4.8
    for i in count:
        var base := roots[i]
        base.rotation.y = yaw+deg_to_rad(angle_degrees)*(-1.0 if not same_hero and i*2 >= count else 1.0)
        var min_x := INF
        var max_x := -INF
        for p in base.get_meta("vertices"):
            var actual: Vector3 = base.basis * p
            min_x = minf(min_x, actual.x)
            max_x = maxf(max_x, actual.x)
            max_h = maxf(max_h, actual.y)
        base.position.x = edge-min_x
        edge += max_x-min_x+gap
    for base in roots:
        base.position.x -= (edge-gap)*0.5
    var aspect: float = float(get_viewport().size.x)/get_viewport().size.y
    camera.size = maxf(max_h+6.0, (edge+gap)/aspect) / zoom
    var focus := Vector3(0, max_h*0.50, 0)
    camera.position = focus + 140.0*Vector3(0, sin(pitch), cos(pitch))
    camera.look_at(focus)
    backdrop.position.z = -70.0
    backdrop.material_override.set_shader_parameter("span", 0.48*camera.size*aspect)

func update_interactive() -> void:
    var names := PackedStringArray()
    for i in HEROES.size():
        if hero < 0 or hero == i:
            names.push_back(HEROES[i] + POSES[pose])
    if not show_lineup(names):
        status.text = "Нет моделей в " + studio_root
        return
    status.text = ("Все герои" if hero == -1 else HERO_TITLES[hero]) + "   ·   " + POSE_TITLES[pose] + "      0–4   герой      Пробел   поза      Мышь   поворот и масштаб      Home   сброс"

func _unhandled_input(event: InputEvent) -> void:
    if event is InputEventKey and event.pressed and not event.echo:
        if event.keycode >= KEY_0 and event.keycode <= KEY_4:
            hero = event.keycode - KEY_1
        elif event.keycode == KEY_SPACE:
            pose = (pose+1) % POSES.size()
        elif event.keycode == KEY_HOME:
            zoom = 1.0
            yaw = 0.0
            pitch_degrees = 11.0
        elif event.keycode != KEY_R:
            return
        update_interactive()
    if event is InputEventMouseMotion and event.button_mask & MOUSE_BUTTON_MASK_LEFT:
        yaw += event.relative.x*0.009
        pitch_degrees = clampf(pitch_degrees + event.relative.y*0.14, 6, 62)
        place()
    if event is InputEventMouseButton and event.pressed:
        if event.button_index == MOUSE_BUTTON_WHEEL_UP:
            zoom = minf(zoom*1.1, 3.2)
        if event.button_index == MOUSE_BUTTON_WHEEL_DOWN:
            zoom = maxf(zoom/1.1, 0.65)
        place()
