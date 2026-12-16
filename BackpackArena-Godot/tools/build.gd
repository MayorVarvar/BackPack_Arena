extends SceneTree

# В каждой строке задаются внешняя нормаль, направление U и направление V.
const SIDES = {
 "south":[Vector3.BACK,Vector3.RIGHT,Vector3.DOWN],
 "north":[Vector3.FORWARD,Vector3.LEFT,Vector3.DOWN],
 "west":[Vector3.LEFT,Vector3.BACK,Vector3.DOWN],
 "east":[Vector3.RIGHT,Vector3.FORWARD,Vector3.DOWN],
 "up":[Vector3.UP,Vector3.RIGHT,Vector3.BACK],
 "down":[Vector3.DOWN,Vector3.RIGHT,Vector3.FORWARD]
}
const CORNERS = [Vector2.ZERO,Vector2.RIGHT,Vector2.ONE,Vector2.DOWN]
const PX = 2
const SIZE = 256
var palette:Dictionary
var rand = RandomNumberGenerator.new()
var baking_atlas:bool

func _initialize():
    baking_atlas = "atlas" in OS.get_cmdline_user_args()
    var spec = JSON.parse_string(FileAccess.get_file_as_string("res://source/parts.json"))
    palette = spec.palette
    var targets=spec.models.keys()
    if "interface" in OS.get_cmdline_user_args():
        targets=JSON.parse_string(FileAccess.get_file_as_string("res://interface.json")).keys()
    for key in targets:
        if "only" in OS.get_cmdline_user_args() and key!=OS.get_cmdline_user_args()[-1]: continue
        build_model(key,spec.models[key])
    print("Baked ",targets.size()," items / ", "atlas" if baking_atlas else "scenes")
    quit()

func paint(img:Image, start:Vector2i, w:int,h:int,part:Array,side:String):
    var m:String=part[0]
    var color=Color(palette[m])
    var wood=m in ["oak","walnut","birch","leather","sand"]
    var shiny=m in ["steel","gold","aqua","ice","glass","iron","violet"]
    var front=side in ["south","north"]
    for j in h:
        for i in w:
            var c=color
            var noise=rand.randf_range(-.047,.047)
            if wood:
                var grain = (i if h>w else j)
                noise+=sin(float(grain)*3.9)*.055
                if part[8]=="Grip" and (i+j)%3==0: c=Color("805235")
                elif w>7 and h>6 and i%6==0: c=c.darkened(.16)
            if front and part[8]=="Blade":
                if i==0: c=c.lightened(.36)
                elif i==w-1: c=c.darkened(.32)
                elif abs(i-w*.5)<.51: c=c.darkened(.1)
            elif (j==0 or i==0) and min(w,h)>1:
                c=c.lightened(.23 if shiny else .13)
            elif (j==h-1 or i==w-1) and min(w,h)>2:
                c=c.darkened(.19 if wood else .15)
            elif shiny and (i+j*2)%13<2:
                c=c.lightened(.14)
            if side=="down": c=c.darkened(.16)
            if side=="up": c=c.lightened(.09)
            img.set_pixel(start.x+i,start.y+j,Color(c.r*(1+noise),c.g*(1+noise),c.b*(1+noise)))

func build_model(key:String,model:Dictionary):
    rand.seed=key.hash()
    var reference=key=="wooden_sword"
    var tex_path="res://source/wood.png" if reference else "res://atlas/"+key+".png"
    var root=Node3D.new()
    root.name=key
    var image=Image.create(SIZE,SIZE,false,Image.FORMAT_RGBA8)
    var mat=StandardMaterial3D.new()
    if not baking_atlas:
        mat.albedo_texture=load(tex_path)
        mat.texture_filter=BaseMaterial3D.TEXTURE_FILTER_NEAREST
        mat.roughness=1.0
        mat.specular_mode=BaseMaterial3D.SPECULAR_DISABLED
    var pen=Vector2i(1,1)
    var row_height=0
    var id=0
    var bounds:AABB
    for part in model.blocks:
        var size=Vector3(part[4],part[5],part[6])
        var mesh=SurfaceTool.new()
        mesh.begin(Mesh.PRIMITIVE_TRIANGLES)
        for side in SIDES:
            var axes=SIDES[side]
            var normal:Vector3=axes[0]
            var u:Vector3=axes[1]*size
            var v:Vector3=axes[2]*size
            var o:Vector3=(normal*size-u-v)*.5
            var uv:Rect2
            if reference:
                var a=part[9][side]
                uv=Rect2(a[0],a[1],a[2]-a[0],a[3]-a[1])
                uv.position/=32
                uv.size/=32
            else:
                var w=maxi(1,roundi(u.length()*PX))
                var h=maxi(1,roundi(v.length()*PX))
                if pen.x+w>=SIZE:
                    pen=Vector2i(1,pen.y+row_height+2)
                    row_height=0
                assert(pen.y+h<SIZE,key)
                if baking_atlas: paint(image,pen,w,h,part,side)
                uv=Rect2((Vector2(pen)+Vector2(.025,.025))/SIZE,Vector2(w-.05,h-.05)/SIZE)
                row_height=maxi(row_height,h)
                pen.x+=w+2
            if not baking_atlas:
                for index in [0,1,2,0,2,3]:
                    var corner:Vector2=CORNERS[index]
                    mesh.set_normal(normal)
                    mesh.set_uv(uv.position+uv.size*corner)
                    mesh.add_vertex(o+corner.x*u+corner.y*v)
        if baking_atlas: continue
        mesh.set_material(mat)
        mesh.index()
        var node=MeshInstance3D.new()
        node.name="%02d_%s" % [id,part[8]]
        node.mesh=mesh.commit()
        node.position=Vector3(part[1],part[2],part[3])
        node.rotation_degrees.z=part[7]
        root.add_child(node)
        node.owner=root
        var local_bounds=node.transform*node.get_aabb()
        bounds=local_bounds if id==0 else bounds.merge(local_bounds)
        id+=1
    if baking_atlas:
        if not reference: assert(image.save_png(tex_path)==OK)
    else:
        for child in root.get_children(): child.position-=bounds.get_center()
        root.set_meta("item_id",key)
        root.set_meta("icon_euler",Vector3(model.view[0],model.view[1],model.view[2]))
        root.set_meta("dimensions",bounds.size)
        var scene=PackedScene.new()
        var err=scene.pack(root)
        assert(err==OK)
        err=ResourceSaver.save(scene,"res://models/"+key+".tscn")
        assert(err==OK)
    root.free()
