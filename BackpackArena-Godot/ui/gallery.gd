extends Control

const BOLD=preload("res://ui/OpenSans-Bold.ttf")
const TEXT=preload("res://ui/OpenSans-Regular.ttf")
const GOLD=Color("f6c275")
const PALE=Color("fff2d6")
const MUTED=Color("9fb3b9")
const EDGE=Color("3a4954")
const TYPES={"ALL":"Все","WEAPON":"Оружие","ARMOR":"Броня","BAG":"Сумки","FOOD":"Еда","PET":"Питомцы","MAGIC":"Магия","POTION":"Зелья","ACCESSORY":"Аксессуары","MATERIAL":"Материалы","UI":"Интерфейс"}
const RARITY={"COMMON":["Обычный","b3c5cd"],"RARE":["Редкий","79beff"],"EPIC":["Эпический","c29bff"],"LEGENDARY":["Легендарный","f2b94c"],"MYTHIC":["Мифический","fc7f73"],"UNIQUE":["Уникальный","5fe0be"],"UI":["Значок","f6c275"]}
const FRONT=["wooden_sword","shield","leather_pouch","healing_potion","apple","bow","iron_chestplate","wolf_pup","amethyst_shard","honey_bottle","diamond_sword","stone_axe","river_rod","amber_trout","bee","soul_lantern","spellbook","great_backpack","crossbow","knight_helm","moon_shell","swarm_crown","gold_ingot","flame_staff"]
const VIEW=Rect2(970,198,420,358)
const PAGE=24
var data:Dictionary
var textures={}
var ordered=[]
var keys=[]
var selected=""
var category="ALL"
var page=0
var links=[]
var hover=""
var search=LineEdit.new()
var stage=preload("res://tools/stage.gd").new()
var turning=false
var drag=false
var origin=Vector2.ZERO
var star_points=[]
var gradient:GradientTexture2D

func _ready():
    data=JSON.parse_string(FileAccess.get_file_as_string("res://catalog.json"))
    data.merge(JSON.parse_string(FileAccess.get_file_as_string("res://interface.json")))
    ordered=FRONT.duplicate()
    for key in data:
        if key not in ordered: ordered.append(key)
        textures[key]=load("res://icons/"+key+".png")
    add_child(stage)
    add_child(search)
    search.position=Vector2(1053,39)
    search.size=Vector2(326,43)
    search.placeholder_text="Поиск по названию или ID"
    search.clear_button_enabled=true
    search.add_theme_font_override("font",TEXT)
    search.add_theme_font_size_override("font_size",17)
    search.add_theme_color_override("font_color",PALE)
    search.add_theme_color_override("font_placeholder_color",MUTED)
    for state in ["normal","focus"]: search.add_theme_stylebox_override(state,StyleBoxEmpty.new())
    search.text_changed.connect(func(_value): filter_items())
    search.focus_entered.connect(queue_redraw)
    search.focus_exited.connect(queue_redraw)
    var rng=RandomNumberGenerator.new()
    rng.seed=177
    for i in 64:
        star_points.append(Vector2(rng.randf_range(988,1376),rng.randf_range(215,523)))
    gradient=GradientTexture2D.new()
    gradient.gradient=Gradient.new()
    gradient.gradient.colors=PackedColorArray([Color("344959"),Color("14202d")])
    gradient.width=400
    gradient.height=400
    gradient.fill=GradientTexture2D.FILL_RADIAL
    gradient.fill_from=Vector2(.5,.5)
    gradient.fill_to=Vector2(.5,0)
    filter_items()

func filter_items():
    keys.clear()
    var query=search.text.strip_edges().to_lower()
    for key in ordered:
        if category!="ALL" and data[key].category!=category: continue
        if query.is_empty() or query in key or query in data[key].name.to_lower(): keys.append(key)
    page=0
    choose(keys[0] if not keys.is_empty() else "")

func choose(key):
    selected=key
    turning=false
    if key!="":
        stage.show_item(key)
        page=floori(keys.find(key)/float(PAGE))
    queue_redraw()

func pages():
    return ceili(keys.size()/float(PAGE))

func change_page(change):
    if pages()<2: return
    page=posmod(page+change,pages())
    choose(keys[page*PAGE])

func advance(step):
    if keys.size()>0: choose(keys[posmod(keys.find(selected)+step,keys.size())])

func _process(delta):
    if turning and selected!="":
        stage.rotate_item(stage.offset+Vector2(delta*.75,0),stage.zoom)
        queue_redraw()

func _input(e):
    if e is InputEventMouseButton and not e.pressed and e.button_index==MOUSE_BUTTON_LEFT:
        drag=false
    if e is InputEventKey and e.pressed:
        if e.keycode==KEY_ESCAPE:
            search.clear()
            search.release_focus()
            category="ALL"
            filter_items()
        elif not search.has_focus():
            match e.keycode:
                KEY_RIGHT: advance(1)
                KEY_LEFT: advance(-1)
                KEY_DOWN: advance(6)
                KEY_UP: advance(-6)
                KEY_PAGEUP: change_page(-1)
                KEY_PAGEDOWN: change_page(1)
                KEY_R: reset_camera()
                KEY_SPACE: turning=not turning
                KEY_F: search.grab_focus()
            queue_redraw()
    if e is InputEventMouseMotion:
        if drag:
            stage.rotate_item(stage.offset+(e.position-origin)*.012,stage.zoom)
            origin=e.position
            queue_redraw()
        var hit=target_at(e.position)
        if hover!=hit:
            hover=hit
            mouse_default_cursor_shape=CURSOR_POINTING_HAND if hit!="" else CURSOR_ARROW
            queue_redraw()
    if e is InputEventMouseButton and e.pressed:
        var hit=target_at(e.position)
        if Rect2(1002,36,386,50).has_point(e.position):
            search.grab_focus()
            return
        search.release_focus()
        if e.button_index in [MOUSE_BUTTON_WHEEL_UP,MOUSE_BUTTON_WHEEL_DOWN]:
            var amount=1 if e.button_index==MOUSE_BUTTON_WHEEL_UP else -1
            if VIEW.has_point(e.position) and selected!="":
                stage.rotate_item(stage.offset,stage.zoom+amount*.09)
                queue_redraw()
            else: change_page(-amount)
        elif e.button_index==MOUSE_BUTTON_LEFT:
            if hit.begins_with("cat/"):
                category=hit.get_slice("/",1)
                filter_items()
            elif hit.begins_with("item/"): choose(hit.get_slice("/",1))
            elif hit.begins_with("page/"):
                page=int(hit.get_slice("/",1))
                choose(keys[page*PAGE])
            else:
                match hit:
                    "prev": change_page(-1)
                    "next": change_page(1)
                    "home": reset_camera()
                    "turn": turning=not turning
                    "view":
                        drag=true
                        origin=e.position
                        turning=false
                        if e.double_click: reset_camera()
            queue_redraw()

func reset_camera():
    turning=false
    if selected!="": stage.rotate_item(Vector2.ZERO,1.0)
    queue_redraw()

func target_at(point):
    for pair in links:
        if pair[0].has_point(point): return pair[1]
    return ""

func text_at(s,x,y,px,color=PALE,font=TEXT,align=HORIZONTAL_ALIGNMENT_LEFT,w=-1):
    draw_string(font,Vector2(x,y),str(s),align,w,px,color)

func middle(s,x,y,px,color=PALE,font=BOLD):
    var width=font.get_string_size(str(s),HORIZONTAL_ALIGNMENT_LEFT,-1,px).x
    text_at(s,round(x-width*.5),y,px,color,font)

func plate(rect,bg,outline,r=6):
    var p=StyleBoxFlat.new()
    p.set_corner_radius_all(r)
    p.set_border_width_all(1)
    p.border_color=outline
    p.bg_color=bg
    draw_style_box(p,rect)

func diamond(pos,r,col):
    draw_colored_polygon(PackedVector2Array([pos+Vector2(0,-r),pos+Vector2(r,0),pos+Vector2(0,r),pos+Vector2(-r,0)]),col)

func stroke(a,b,c,width=1):
    draw_line(a,b,c,width,true)

func button(id,rect,title,active=false):
    links.append([rect,id])
    var lit=hover==id
    plate(rect,Color("483a2c") if active else (Color("2a3c48") if lit else Color("1b2935")),GOLD if active or lit else EDGE)
    middle(title,rect.get_center().x,rect.get_center().y+6,16,GOLD if active else PALE if lit else Color("c1cdd3"))

func _draw():
    links.clear()
    draw_rect(Rect2(0,0,1440,900),Color("101923"))
    draw_rect(Rect2(0,0,1440,104),Color("141f2b"))
    draw_rect(Rect2(0,0,1440,3),Color("d9a95e"))
    stroke(Vector2(0,103),Vector2(1440,103),Color("3a3936"))
    draw_texture_rect(textures.great_backpack,Rect2(31,20,69,69),false)
    text_at("Backpack",110,67,34,PALE,BOLD)
    text_at("Arena",276,67,34,GOLD,BOLD)
    stroke(Vector2(400,35),Vector2(400,77),EDGE,2)
    text_at("Каталог предметов",428,64,23,Color("cddee3"),BOLD)
    plate(Rect2(1004,35,385,49),Color("0f1922"),GOLD if search.has_focus() else EDGE,8)
    draw_arc(Vector2(1030,57),8,0,TAU,32,MUTED,2,true)
    stroke(Vector2(1036,63),Vector2(1043,70),MUTED,2)
    var x=40
    var ws=[70,115,98,98,81,120,104,101,145,145,183]
    var i=0
    for cat in TYPES:
        button("cat/"+cat,Rect2(x,126,ws[i],44),TYPES[cat],cat==category)
        x+=ws[i]+10
        i+=1
    for j in PAGE:
        var idx=page*PAGE+j
        if idx>=keys.size(): break
        item_slot(keys[idx],Rect2(40+(j%6)*151,195+floori(j/6.0)*151,140,140))
    if keys.is_empty():
        middle("Ничего не найдено",487,423,25)
        middle("Измените запрос или выберите другую категорию",487,460,17,MUTED,TEXT)
    else:
        info()
        bottom()

func item_slot(key,rect):
    var def=data[key]
    var name_color=Color(RARITY[def.rarity][1])
    var active=key==selected
    var hot=hover=="item/"+key
    var id="item/"+key
    links.append([rect,id])
    plate(rect,Color("3c3229") if active else Color("283947") if hot else Color("1a2834"),GOLD if active else name_color if hot else EDGE,8)
    if active: plate(rect.grow(-4),Color.TRANSPARENT,Color("896841"),5)
    var pos=rect.position
    diamond(pos+Vector2(15,15),5,name_color)
    var width=92 if hot else 87
    var texrect=Rect2(pos.x+70-width*.5,pos.y+6,width,width)
    draw_texture_rect(textures[key],Rect2(texrect.position+Vector2(2,4),texrect.size),false,Color(0,0,0,.26))
    draw_texture_rect(textures[key],texrect,false)
    var label=def.name
    var lines=[""]
    for word in label.split(" "):
        var extended=(lines[-1]+" "+word).strip_edges()
        if BOLD.get_string_size(extended,HORIZONTAL_ALIGNMENT_LEFT,-1,14).x>121 and lines[-1]!="":
            lines.append(word)
        else: lines[-1]=extended
    for line in lines.size():
        middle(lines[line],pos.x+70,pos.y+119-9*(lines.size()-1)+line*18,14,GOLD if active else Color("e1e9e9"))

func bottom():
    text_at("%d из %d" % [keys.size(),data.size()],42,849,17,MUTED)
    if pages()<=1: return
    var w=46*(pages()+2)
    var x=roundi(487-w/2.0)
    button("prev",Rect2(x,818,40,44),"‹")
    for n in pages():
        button("page/"+str(n),Rect2(x+(n+1)*46,818,40,44),str(n+1),n==page)
    button("next",Rect2(x+(pages()+1)*46,818,40,44),"›")
    text_at("Стр. %d / %d" % [page+1,pages()],820,849,16,MUTED)

func info():
    var def=data[selected]
    var accent=Color(RARITY[def.rarity][1])
    plate(Rect2(959,195,441,666),Color("192631"),Color("57606a"),10)
    draw_texture_rect(gradient,Rect2(968,204,423,350),false)
    for point in star_points:
        draw_circle(point,1,Color("ffffff2b"))
    var c=Vector2(1180,378)
    var ink=Color("abc6c32a")
    for radius in [122,143,148]: draw_arc(c,radius,0,TAU,120,ink,1,true)
    for tick in 48:
        var dir=Vector2.from_angle(tick*PI/24)
        stroke(c+dir*148,c+dir*(135 if tick%6==0 else 143),ink)
        if tick%12==0: diamond(c+dir*153,5,Color("c89c5f"))
    var area=Rect2(1027,225,306,306)
    draw_texture_rect(stage.get_texture(),Rect2(area.position+Vector2(3,8),area.size),false,Color(0,0,0,.33))
    draw_texture_rect(stage.get_texture(),area,false)
    links.append([VIEW,"view"])
    text_at("3D",985,233,16,GOLD,BOLD)
    text_at("%03d" % (ordered.find(selected)+1),1336,233,16,MUTED,BOLD)
    middle("Тяните мышью для поворота  ·  Колесо для масштаба",1180,544,13,MUTED,TEXT)
    stroke(Vector2(978,561),Vector2(1382,561),EDGE)
    text_at(def.name,984,604,25,PALE,BOLD)
    diamond(Vector2(990,628),5,accent)
    text_at(RARITY[def.rarity][0]+"  ·  "+TYPES[def.category],1004,634,16,accent)
    if def.category=="UI":
        stroke(Vector2(984,655),Vector2(1377,655),EDGE)
        text_at("ID",984,692,16,MUTED)
        text_at(selected,1120,692,16,PALE,BOLD)
        text_at("Размеры",984,725,16,MUTED)
        var sizes=[16,24,32,48]
        for i in sizes.size():
            var width=sizes[i]
            draw_texture_rect(textures[selected],Rect2(1120+i*64,719-width/2.0,width,width),false)
        text_at("Деталей модели",984,766,16,MUTED)
        text_at(str(stage.current.get_child_count()),1348,766,16,PALE,BOLD)
    else:
        draw_item_details(def)
    button("turn",Rect2(983,793,189,45),"Остановить" if turning else "Вращать",turning)
    button("home",Rect2(1185,793,190,45),"Сбросить вид")

func draw_item_details(def):
    draw_texture_rect(textures.gold_ingot,Rect2(1321,614,27,27),false)
    text_at(str(int(def.price)),1354,634,17,GOLD,BOLD)
    stroke(Vector2(984,655),Vector2(1377,655),EDGE)
    var rows=def.get("shape",["X"])
    var count=0
    var stars=0
    var max_w=0
    for row in rows:
        count+=row.count("X")
        stars+=row.count("*")
        max_w=maxi(max_w,row.length())
    var size_px=mini(24,floori(91.0/maxi(max_w,rows.size())))
    for j in rows.size():
        for i in rows[j].length():
            var pos=Vector2(1042+(i-max_w*.5)*size_px,720+(j-rows.size()*.5)*size_px)
            var tile=rows[j][i]
            if tile=="X": plate(Rect2(pos,Vector2.ONE*(size_px-2)),Color("825b36"),GOLD,3)
            elif tile=="*": diamond(pos+Vector2.ONE*(size_px*.5-1),5,Color("95e3cc"))
    text_at("Ячеек",1120,694,16,MUTED)
    text_at(str(count),1348,694,16,PALE,BOLD)
    text_at("Звёздных ячеек",1120,724,16,MUTED)
    text_at(str(stars),1348,724,16,PALE,BOLD)
    text_at("Деталей модели",1120,754,16,MUTED)
    text_at(str(stage.current.get_child_count()),1348,754,16,PALE,BOLD)
