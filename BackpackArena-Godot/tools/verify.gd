extends SceneTree

func _initialize():
    run.call_deferred()

func run():
    var gallery=load("res://gallery.tscn").instantiate()
    root.add_child(gallery)
    var data=gallery.data
    var total=0
    var hashes={}
    var seen={}
    assert(data.size()==157 and gallery.keys.size()==157)
    assert(gallery.pages()==7 and gallery.selected=="wooden_sword")
    for cat in gallery.TYPES:
        if cat=="ALL": continue
        gallery.category=cat
        gallery.filter_items()
        assert(gallery.keys.size()>0)
        for key in gallery.keys:
            assert(not seen.has(key))
            seen[key]=true
            gallery.choose(key)
            var model=gallery.stage.current
            assert(model.name==key and model.get_meta("item_id")==key)
            total+=model.get_child_count()
            for node in model.get_children():
                assert(node is MeshInstance3D and node.mesh.get_faces().size()==36)
                assert(node.get_active_material(0).albedo_texture!=null)
            var icon=gallery.textures[key].get_image()
            assert(icon.get_size()==Vector2i(256,256))
            var used=icon.get_used_rect()
            assert(used.position.x>0 and used.position.y>0 and used.end.x<256 and used.end.y<256)
            assert(used.size.x>=30 and used.size.y>=30)
            var identity=hash(icon.get_data())
            assert(not hashes.has(identity),key)
            hashes[identity]=key
            gallery.stage.rotate_item(Vector2(.83,.27),1)
            assert(gallery.stage.camera.size>0)
    assert(seen.size()==data.size())
    gallery.category="UI"
    gallery.filter_items()
    assert(gallery.keys.size()==12)
    for key in ["ui_reroll","ui_craft","tile_banish","ui_hand"]:
        assert(key in gallery.keys)
    assert(data.values().filter(func(entry):return entry.category!="UI").size()==145)
    gallery.category="ALL"
    for query in ["МЕЧ","tide_rod","треска","Латные","Выкуп","Изгнание"]:
        gallery.search.text=query
        gallery.filter_items()
        assert(gallery.keys.size()>0)
    gallery.search.text="xyzxyzxyz"
    gallery.filter_items()
    assert(gallery.keys.is_empty())
    gallery.search.text=""
    gallery.filter_items()
    gallery.change_page(-1)
    assert(gallery.page==6)
    gallery.change_page(1)
    assert(gallery.page==0)
    print("OK: ",seen.size()," scenes, ",total," meshes, ",hashes.size()," unique icons, 10 categories, search and pagination")
    quit()
