extends SceneTree
# PNG для сетки BackpackArena. Запускать после render.gd с путём к каталогу вывода.
func _initialize():
    run.call_deferred()

func footprint(rows:Array):
    var lo=Vector2i(99,99)
    var hi=Vector2i.ZERO
    for j in rows.size():
        for i in rows[j].length():
            if rows[j][i]=="X":
                lo=lo.min(Vector2i(i,j))
                hi=hi.max(Vector2i(i,j))
    return hi-lo+Vector2i.ONE

func run():
    var output=OS.get_cmdline_user_args()[0]
    DirAccess.make_dir_recursive_absolute(output+"/big")
    var stage=preload("res://tools/stage.gd").new()
    root.add_child(stage)
    var catalog=JSON.parse_string(FileAccess.get_file_as_string("res://catalog.json"))
    var count=0
    for key in catalog:
        if "only" in OS.get_cmdline_user_args() and key!=OS.get_cmdline_user_args()[-1]: continue
        var item=catalog[key]
        var icon=load("res://icons/"+key+".png").get_image()
        icon.resize(64,64,Image.INTERPOLATE_LANCZOS)
        icon.fix_alpha_edges()
        var err=icon.save_png(output+"/"+key+".png")
        assert(err==OK)
        if item.category=="BAG": continue
        var cells=footprint(item.get("shape",["X"]))
        var pixels=cells*72
        stage.show_item(key)
        # Для узких предметов выравниваем продольную ось в ячейках рюкзака.
        if cells.y>cells.x:
            var rot:Vector3=stage.current.get_meta("icon_euler")*PI/180
            stage.initial=Basis(Vector3.RIGHT,rot.x)*Basis(Vector3.UP,rot.y)
            stage.rotate_item(Vector2.ZERO,1.0)
        await RenderingServer.frame_post_draw
        var frame=stage.get_texture().get_image()
        var image=frame.get_region(frame.get_used_rect())
        var scale=minf(float(pixels.x-12)/image.get_width(),float(pixels.y-12)/image.get_height())
        image.resize(maxi(1,roundi(image.get_width()*scale)),maxi(1,roundi(image.get_height()*scale)),Image.INTERPOLATE_LANCZOS)
        var sprite=Image.create(pixels.x,pixels.y,false,image.get_format())
        sprite.blit_rect(image,Rect2i(Vector2i.ZERO,image.get_size()),(pixels-image.get_size())/2)
        sprite.fix_alpha_edges()
        for i in (1 if cells==Vector2i.ONE else 4):
            err=sprite.save_png(output+"/big/"+key+"_r"+str(i)+".png")
            assert(err==OK)
            sprite.rotate_90(CLOCKWISE)
            count+=1
    print("Inventory: ",catalog.size()," icons, ",count," rotated sprites")
    quit()
