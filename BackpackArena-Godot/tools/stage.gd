extends SubViewport

var pivot:Node3D
var camera:Camera3D
var current:Node3D
var initial:Basis
var zoom_size:float
var offset:=Vector2.ZERO
var zoom:=1.0

func _init():
    size=Vector2i(512,512)
    transparent_bg=true
    own_world_3d=true
    render_target_update_mode=SubViewport.UPDATE_ONCE
    msaa_3d=Viewport.MSAA_4X
    pivot=Node3D.new()
    add_child(pivot)
    camera=Camera3D.new()
    camera.projection=Camera3D.PROJECTION_ORTHOGONAL
    camera.position.z=62
    camera.environment=Environment.new()
    camera.environment.background_mode=Environment.BG_COLOR
    camera.environment.ambient_light_source=Environment.AMBIENT_SOURCE_COLOR
    camera.environment.ambient_light_color=Color("fff7ec")
    camera.environment.ambient_light_energy=.55
    add_child(camera)
    light(Vector3(-.6,.85,.85),1.03,Color("fffaf3"))
    light(Vector3(.5,.4,-.86),.85,Color("daefff"))

func light(direction:Vector3,energy:float,tone:Color):
    var sun=DirectionalLight3D.new()
    sun.light_energy=energy
    sun.light_color=tone
    add_child(sun)
    sun.basis=Basis.looking_at(-direction)

func show_item(key:String):
    if current: current.free()
    current=load("res://models/"+key+".tscn").instantiate()
    pivot.add_child(current)
    var rot:Vector3=current.get_meta("icon_euler")*PI/180
    initial=Basis(Vector3.RIGHT,rot.x)*Basis(Vector3.UP,rot.y)*Basis(Vector3.BACK,rot.z)
    pivot.basis=initial
    rotate_item(Vector2.ZERO,1.0)

func rotate_item(delta:Vector2,scale_factor:float):
    offset=delta
    zoom=clampf(scale_factor,.55,1.8)
    pivot.basis=Basis(Vector3.RIGHT,delta.y)*Basis(Vector3.UP,delta.x)*initial
    # При вращении диагональный клинок может оказаться длиннее исходного кадра.
    var bounds:AABB
    for part in current.get_children():
        var extent=pivot.transform*part.transform*part.get_aabb()
        bounds=extent if part.get_index()==0 else bounds.merge(extent)
    var needed=maxf(bounds.size.x,bounds.size.y)*1.16
    if delta==Vector2.ZERO: zoom_size=needed
    camera.position=Vector3(bounds.get_center().x,bounds.get_center().y,62)
    camera.size=maxf(needed,zoom_size)/zoom
    render_target_update_mode=SubViewport.UPDATE_ONCE
