extends SceneTree
func _initialize():
    run.call_deferred()

func run():
    var stage=preload("res://tools/stage.gd").new()
    root.add_child(stage)
    var catalog=JSON.parse_string(FileAccess.get_file_as_string("res://catalog.json"))
    var controls=JSON.parse_string(FileAccess.get_file_as_string("res://interface.json"))
    if "interface" in OS.get_cmdline_user_args(): catalog.clear()
    catalog.merge(controls)
    var count=0
    for key in catalog:
        if "only" in OS.get_cmdline_user_args() and key!=OS.get_cmdline_user_args()[-1]: continue
        stage.show_item(key)
        await RenderingServer.frame_post_draw
        var image=stage.get_texture().get_image()
        image.resize(256,256,Image.INTERPOLATE_LANCZOS)
        var used=image.get_used_rect()
        if used.size.x<10 or used.size.y<10 or used.size.x>=256 or used.size.y>=256: push_error("Bounding box "+key+str(used))
        image.fix_alpha_edges()
        var error=image.save_png("res://icons/"+key+".png")
        assert(error==OK)
        if controls.has(key) and "export" in OS.get_cmdline_user_args():
            var out_dir=OS.get_cmdline_user_args()[-1]
            DirAccess.make_dir_recursive_absolute(out_dir)
            for texture in controls[key].textures:
                var export_img=image.duplicate()
                var side=96 if texture.ends_with("_l") else 64
                export_img.resize(side,side,Image.INTERPOLATE_LANCZOS)
                export_img.fix_alpha_edges()
                error=export_img.save_png(out_dir+"/"+texture+".png")
                assert(error==OK)
        count+=1
    print("Godot rendered ",count," icons")
    quit()
