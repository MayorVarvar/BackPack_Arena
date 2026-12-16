"""Размеры деталей в единицах эталонного меча. +Y вверх, +Z к зрителю."""
import math, json, yaml
from pathlib import Path
src = Path(__file__).parent
items = yaml.safe_load((src / 'items.yml').read_text())['items']
models = {}
W,D,L,H,I,S,K,G,Y,R,B,T,A,P,F,V,O,E,U,C,Q,N,Z,X = (
 'oak','walnut','leather','birch','steel','stone','iron','gold','honey','red','blue','aqua','ice',
 'violet','leaf','pine','orange','ink','cream','coal','glass','sand','white','pink')
palette = dict(zip([W,D,L,H,I,S,K,G,Y,R,B,T,A,P,F,V,O,E,U,C,Q,N,Z,X],
 'b88a52 7a5230 583621 e3b97d b9cad6 808998 485568 f6bd36 f0971b d84136 3774c9 20c9c0 94deff 9753d7 83c236 248051 e56624 1c1825 ffe3b5 383348 bde9f0 cd996a fff9e7 f48b9b'.split()))
def begin(key, roll=0, pitch=15, yaw=-23):
    global parts
    assert key in items and key not in models, key
    parts=[]
    models[key]={'view':[pitch,yaw,roll],'blocks':parts}
def box(m,x,y,z,w,h,d,r=0,tag=''):
    assert min(w,h,d)>0
    parts.append([m,x,y,z,w,h,d,r,tag or m])
def bar(m,x,y,u,v,z=0,w=1,d=1):
    box(m,(x+u)/2,(y+v)/2,z,w,math.hypot(u-x,v-y)+.2,d,math.degrees(math.atan2(x-u,v-y)))
def gem(m,x,y,z,r=1.5):
    box(m,x,y,z,r,r,r*.56,45,'Jewel')
    box(Z,x-r*.17,y+r*.15,z+r*.29,r*.27,r*.27,.16,0,'Glint')
def sphere(m,x,y,z,r):
    # Ступенчатый силуэт без скругления рёбер.
    for i in range(3):
        size=[r*1.52]*3
        size[i]=r*2
        box(m,x,y,z,*size)
def flames(x,y,z,c=O,core=Y):
    box(c,x,y,z,4,4,3)
    box(c,x-1,y+2,z,1.8,3,2)
    box(c,x+1.6,y+1,z,1.8,3,2)
    box(core,x,y-.3,z+1,2.4,2.9,1.8)
    box(U,x,y-.8,z+1.7,1.1,1.9,1.2)
def grip(y=0,l=5,w=1.4):
    box(L,0,y,0,w,l,w,0,'Grip')
    for s in (-1,1): box(D,0,y+s*(l-.55)/2,0,w+.3,.6,w+.3)
def crown(y,z=0):
    box(G,0,y,z,8,2,5)
    for x in (-3,0,3): box(G,x,y+1.5,z,1.6,2 if x else 3,4)
    gem(R,0,y,z+2.55,1.8)
def fruit(m,x,y,z,r):
    sphere(m,x,y,z,r)
    box(D,x,y+r+.6,z,.9,1.8,.9,-10)
    box(V if m==G else F,x+1.2,y+r+1,z,2.4,1.1,1,25)
    box(U,x-r*.46,y+r*.42,z+r,r*.4,r*.36,.3)
# Исходная геометрия и UV деревянного меча.
ref=json.loads((src/'wooden_sword.bbmodel').read_text())
begin('wooden_sword',-45,12,-12)
for e in ref['elements']:
    a,b=e['from'],e['to']
    box(W,*[(n+p)*.5-8 for n,p in zip(a,b)],*[p-n for n,p in zip(a,b)],0,e['name'])
    parts[-1].append({d:f['uv'] for d,f in e['faces'].items()})
for key,metal,trim,jewel,w,h in [
 ('iron_sword',I,D,K,2.2,9),('diamond_sword',T,G,A,2.7,9),('golden_sword',G,K,R,2.3,9),
 ('stormblade',B,I,A,2.5,10),('leaf_blade',F,V,Y,3,9),('stone_sword',S,D,K,2.5,8),
 ('flint_knife',K,W,I,2.5,5),('titan_greatsword',I,K,O,4.4,11),('geode_sword',P,C,X,3.1,9),
 ('butcher_cleaver',I,D,S,5,7),('thorn_cleaver',V,D,F,4,8),('dragon_tooth',U,R,Y,2.8,7)]:
    begin(key,-43 if h>=8 else -34,12,-15)
    grip(-2,4)
    box(trim,0,-4,0,2,1.45,2)
    box(trim,0,.4,0,w+3.4,1.5,2)
    box(metal,0,1.12+h/2,0,w,h,1.5,0,'Blade')
    if key=='butcher_cleaver':
        box(K,1.4,7,0.8,.85,.85,.2)
        box(Z,-2.36,4.7,0,.45,7,.95)
    else:
        for i,k in enumerate([.72,.4]):
            box(metal,(i+1)*(.52 if key=='dragon_tooth' else 0),1.6+h+i*.93,0,w*k,1,1.2-i*.3)
        box(trim,0,1.1+h*.32,.77,.45,h*.64,.22)
    if key not in ('flint_knife','stone_sword','iron_sword'):
        for s in (-1,1):
            box(trim,s*(w+2.5)/2,1,0,1.15,2.3,1.6,-s*24)
        gem(jewel,0,.6,1.1,1.8)
    if key in ['thorn_cleaver','geode_sword','stormblade','leaf_blade']:
        for i in range(3):
            box(jewel,w/2,2+i*2,0,1,2.35,1,-34)
for key,m,t,kind in [
 ('stone_axe',S,W,'axe'),('woodcutter_axe',I,D,'axe'),('netherite_axe',C,P,'double'),
 ('harvest_greataxe',G,V,'double'),('deep_pick',T,K,'pick'),('war_pick',I,G,'beak'),
 ('starforged_pickaxe',P,G,'pick'),('fury_scythe',C,R,'scythe'),('champion_halberd',I,R,'pole')]:
    begin(key,-32,13,-21)
    box(W,0,0,0,1.5,15,1.5)
    grip(-5.3,4,1.55)
    box(t,0,5.6,0,2.5,3.8,2.4)
    if kind in ('axe','double','pole'):
        for s in ([-1,1] if kind=='double' else [-1]):
            box(m,2*s,5.5,0,2.6,3,1.8)
            box(m,3.8*s,5.4,0,2.2,5,1.65)
            box(m,5*s,5.3,0,1.1,6,1.35)
            box(U if m==G else I,5.7*s,5.3,0,.5,5.8,1)
        if kind!='double': box(m,1.9,5.6,0,1.6,2,1.8)
        if kind=='pole':
            box(m,0,9,0,1.5,4,1.5)
            box(m,0,11.3,0,.75,1,1)
    else:
        for s in ([-1,1] if kind!='scythe' else [-1]):
            n=5 if kind=='scythe' else (1 if kind=='beak' and s==1 else 3)
            for i in range(n):
                box(m,s*(1.9+1.65*i),6-.36*i*i,0,2.1+i*.36,2.3-.17*i,1.5,-s*min(i*17,65))
    if kind!='axe': gem(T if m!=T else P,0,5.8,1.25)
for key,m,t,n in [('trident',T,H,3),('iron_glaive',I,R,1),('ice_spear',A,B,1),
                  ('guardian_javelin',G,T,1),('harpoon',K,I,1)]:
    begin(key,-42,10,-16)
    box(D,0,-1,0,1.2,14,1.2)
    box(t,0,-7.5,0,1.6,1.2,1.6)
    box(t,0,4.7,0,2.2,1.5,2.1)
    box(m,0,7,0,1.2 if n==3 else 2.2,4,1.5)
    box(m,0,9.5,0,1.2,1.5,1)
    box(m,0,10.4,0,.6,.8,.7)
    if n==3:
        box(m,0,5.5,0,6,1.2,1.4)
        for s in [-1,1]: box(m,s*2.6,7,0,1,4,1.2)
    elif key=='harpoon':
        bar(I,-2.5,5,0,8,0,1.2)
    elif key=='iron_glaive':
        box(R,2.1,4,0,3,.8,.8,-20)
    else: gem(t,0,6,.86,1.25)
for key,m,t in [('mace',S,I),('flail',K,I),('morning_star',K,G)]:
    begin(key,-36)
    grip(-4,6)
    box(D,0,-.8,0,1.4,5,1.4)
    x,y=0,4
    if key=='flail':
        for i in range(4): box(I,-i,1.5+.85*i,0,1.5,1.5,1.3,45)
        x,y=-5,5.4
    sphere(m,x,y,0,2.8)
    if key=='mace':
        for i in (-2,2): box(t,0,y+i,0,6,1.2,6)
    else:
        for i in range(0,360,45):
            a=math.radians(i)
            box(t,x-3.4*math.sin(a),y+3.4*math.cos(a),0,1,2,1,i)
        gem(t,x,y,3,2)
def arrow(x,y,m,t,z=0):
    box(W,x,y,z,.7,10,.7)
    box(m,x,y+5,z,1.7,1.7,1.1,45)
    for s in [-1,1]: box(t,x+s*.54,y-4,z,.82,2.7,.8,-s*24)
for key,m,t in [('bow',W,D),('ancient_bow',V,G),('falcon_bow',H,I),('crossbow',D,S),('gale_crossbow',B,A)]:
    cross='cross' in key
    begin(key,-38 if cross else -30,16,-24)
    if cross:
        box(W,0,0,0,2,14,2)
        box(t,0,-4,0,2.5,1.6,2.5)
        arrow(0,2,I,R,1.35)
    for s in [-1,1]:
        pts=[(0,0),(2.8*s,-.6),(5.5*s,-2),(7*s,-4.4)]
        for i,((x,y),(u,v)) in enumerate(zip(pts,pts[1:])):
            if cross: bar(m,x,y+3,u,v+3,0,1.48-i*.2,1.5)
            else: bar(m,y,x,v,u,0,1.48-i*.2,1.5)
        if cross: bar(U,7*s,-1.4,0,-2.8,.8,.32,.32)
        else: bar(U,-4.4,7*s,-4.4,0,0,.32,.32)
        box(t,5*s if cross else -1.5,1.4 if cross else s*5,0,1.8,1.9,1.8,30*s)
    if not cross: grip(0,3.5,1.55)
    if key in ('ancient_bow','gale_crossbow','falcon_bow'): gem(T,0,0,1)
for key,m,t in [('blaze_rod',Y,O),('flame_staff',O,G),('elemental_staff',B,G),
 ('ember_wand',R,O),('spark_wand',Y,P),('magma_staff',R,C),('rime_scepter',A,I),
 ('phoenix_torch',O,R),('frostfire_torch',B,T)]:
    begin(key,-39,12,-18)
    box(m if key=='blaze_rod' else D,0,-1,0,1.7,12,1.7)
    for y in (-6,2,4): box(t,0,y,0,2.3,1,2.3)
    if 'torch' in key or key=='flame_staff':
        flames(0,6,0,m,A if m==B else Y)
    elif key!='blaze_rod':
        gem(m,0,6.6,0,3.9)
        for s in [-1,1]:
            bar(t,s*.75,3.5,s*3,5.7,0,1.1,1.45)
            box(t,s*3,6.4,0,1,2,1.5)
        if key=='elemental_staff': gem(R,0,9.7,0,1.55)
        if key=='spark_wand': box(U,0,6.6,1.1,.8,4,.6)
    else:
        for s in [-1,1]: box(t,s*1.15,s*2,0,.75,4,.7)
# Сумки, латы и щиты
def pouch(x,y,z,w,h,m,t,clasp=True):
    box(m,x,y,z,w,h,4)
    box(m,x,y-h/2,z,w-1.6,1,3)
    box(t,x,y+h*.32,z+.2,w+.3,2.1,4.4)
    box(L,x,y+.55,z+2.25,1.8,h*.64,.6)
    if clasp: box(G,x,y,z+2.72,1.7,1.45,.65)
for key,m,t,w,h in [('tiny_pouch',N,D,6,6),('leather_pouch',D,W,9,9),('twin_pouch',O,D,6,6),
                     ('long_tube',D,H,14,4),('satchel',W,D,12,8),('corner_bag',V,D,6,10),
                     ('great_backpack',V,W,10,12),('belt_pouch',L,W,6,6)]:
    begin(key)
    if key=='long_tube':
        box(m,0,0,0,w,h,h)
        for s in [-1,1]:
            box(t,s*6.6,0,0,1.5,4.5,4.5)
            bar(L,0,5,s*6,2,0,.8,.8)
        box(G,0,0,0,1.5,4.6,4.6)
    elif key in ('twin_pouch','belt_pouch'):
        box(L,0,1,0,16,2,1.2)
        for s in [-1,1]: pouch(s*3.6,0,1,w,h,m,t)
        if key=='belt_pouch': gem(I,0,1,2.5,2)
    else:
        pouch(0,0,0,w,h,m,t)
        if key=='corner_bag': pouch(6,-2.5,0,6,5,D,W)
        if key in ['great_backpack','satchel','leather_pouch']:
            box(L,0,h*.5+1,-1,5,1.1,1.5)
            for s in (-1,1):
                box(L,s*2,h*.5,-1,1,2,1)
                if key=='great_backpack': pouch(6.6*s,-2,0,3.8,6,D,H)
                elif key=='satchel': box(G,4.7*s,1.5,2.4,.85,.85,.45)
        if key=='great_backpack': pouch(0,-3,2.1,7,4,W,D)
for key,m,t,center in [('shield',W,I,K),('reinforced_shield',B,I,G),('guardian_shield',B,G,T),('spiked_shield',D,K,I),('honeycomb_shield',Y,D,G)]:
    begin(key)
    for i in range(-2,3):
        h=[13,11.8,10][abs(i)]
        box(m,2.3*i,6-h/2,0,2.3,h,1.8)
    box(t,0,6,0,12.4,1.1,2.4)
    for s in [-1,1]:
        box(t,s*5.8,1,0,1.1,10.8,2.4)
        bar(t,5.8*s,-4,0,-7,0,1.1,2.4)
        box(t,0,3.2*s,1,11,1,.65)
        for k in [-1,1]: box(center,5*s,3.2*k,1.5,.7,.7,.5)
    box(t,0,0,1.25,5,5,1.35,45 if key=='guardian_shield' else 0)
    if key=='shield': box(I,0,0,2,3.25,3.25,1)
    else: gem(center,0,0,2.1,3.6)
    if key=='reinforced_shield':
        for s in [-1,1]:
            box(K,s*3.85,0,1.4,1.8,10.5,1.1)
            for k in [-1,1]: box(G,s*3.85,k*3.2,2,1.1,1.1,.8)
        box(G,0,0,1.35,1.5,12,1.1)
    if key=='spiked_shield':
        for s in [-1,1]:
            for k in [-1,1]: box(I,4*s,3.25*k,2.55,1.35,1.35,3.1)
    if key=='honeycomb_shield':
        for s in [-1,1]:
            for k in [-1,1]: gem(G,3.35*s,k*2,1.25,1.75)
for key,m,t in [('iron_chestplate',I,K),('chainmail',S,I),('netherite_plate',C,P),('paladin_armor',U,G)]:
    begin(key)
    box(m,0,0,0,10,9,5.7)
    box(t,0,-4,0,9.5,1.9,6)
    box(t,0,4,.5,5,1.55,5.4)
    box(E,0,4.5,0,4.4,1,4)
    for s in (-1,1):
        box(m,s*5,3,0,4.25,4,6.6)
        box(t,s*5,1,0,4.25,1,6.8)
        box(m,s*2.35,.8,2.85,4.45,3.9,.86)
    if key=='chainmail':
        for i in range(-3,4):
            for j in range(-1,2): box(K,i*1.35,.6+j*1.35,3.32,.82,.82,.3,45)
    else:
        box(t,0,-2,3,8.5,.6,.5)
        gem(R if m==U else t,0,1,3.4,2.4)
for key,m,t in [('leather_cap',D,W),('knight_helm',I,K),('spiked_pauldron',K,S)]:
    begin(key)
    box(m,0,2,0,10,4,8)
    box(m,0,4,0,8,2,6)
    box(t,0,.35,0,11,1.5,9)
    for s in [-1,1]: box(m,4.3*s,-1,0,1.6,3.9,7)
    if key=='knight_helm':
        box(E,0,-1.7,0,8,4.2,7)
        for x in range(-3,4,2): box(I,x,-2.65,4,1.32,3.15,1.6)
        box(I,0,-4.3,0,9,1.2,8)
        box(R,0,6,0,2,3,6)
        box(R,0,5,-4,2,2,3)
    if key=='spiked_pauldron':
        for s in [-1,0,1]: box(I,s*3.6,6-abs(s),0,1.4,4,1.7,-s*28)
for key,m,t in [('plate_greaves',I,K),('leather_boots',D,H)]:
    begin(key)
    for s in [-1,1]:
        h=10 if m==I else 6
        box(m,2.75*s,h/2,0,4.5,h,5)
        box(t,2.75*s,h,0,5,1.7,5.5)
        box(m,2.75*s,1,2,4.5,3,7)
        box(L,2.75*s,-.6,1.5,4.6,.9,8.4)
        box(G,2.75*s,3.8,2.5,2.3,1,.5)
begin('armor_stand')
box(S,0,-7,0,9,1.5,6)
for s in [-1,1]: box(W,2*s,-4,0,1.5,6,1.5)
box(D,0,-1,0,7,1.5,2)
box(W,0,3,0,2,9,2)
box(W,0,4,0,12,1.5,2)
for s in [-1,1]: box(D,s*5,1,0,1.4,6,1.4)
begin('fortress_gate')
for s in [-1,1]:
    box(S,s*5.5,0,0,4,12,5)
    box(K,s*5.5,5.3,0,4.6,2.1,5.5)
    for i in [-1,1]: box(S,s*5.5+i*1.6,7,0,1.4,2,5)
    box(E,s*5.5,2,2.6,.9,2.6,.5)
box(S,0,3.5,0,8,3,4)
for x in [-2.7,-.9,.9,2.7]: box(D,x,-1,0,1.75,9.6,1.7)
for y in [1,-4]: box(K,0,y,.95,7.6,1,.65)
gem(G,0,3.5,2.3,2.2)
# Еда, ингредиенты, зелья
for key,m in [('healing_potion',R),('swiftness_potion',A),('strength_potion',O),('poison_splash',V),
              ('mana_potion',B),('honey_bottle',Y),('royal_jelly',G)]:
    begin(key, -22 if key=='poison_splash' else 0)
    box(W,0,5,0,3.3,2.8,3.3)
    box(Q,0,3.8,0,4.4,1.2,4.4)
    box(Q,0,2,0,3.2,2.6,3.2)
    box(Q,0,.5,0,6.7,1.5,5.8)
    box(m,0,-2,0,8,4.4,6.4)
    box(m,0,-4.35,0,6,1.2,5.4)
    box(Z,-2.7,-1,3.26,.75,1.7,.3)
    box(U,-1.8,.4,3.01,.85,.8,.3)
    if key=='healing_potion':
        box(Z,.5,-2,3.26,3,.9,.28)
        box(Z,.5,-2,3.28,.9,3,.31)
    elif key in ['royal_jelly','honey_bottle']:
        box(D,0,1.4,0,5.6,1,4.8)
        gem(U,0,-2,3.35,2.6)
        if key=='royal_jelly': crown(5)
    elif key=='poison_splash':
        box(C,0,-2,3.3,3,2.5,.4)
        for s in [-1,1]: box(F,s*.8,-1.7,3.55,.65,.7,.25)
    else: gem(A if m==B else U,0,-2,3.3,2)
for key,m in [('apple',R),('golden_apple',G),('golden_fruit',Y)]:
    begin(key)
    fruit(m,0,0,0,4.2)
    if key=='golden_fruit':
        gem(T,0,0,4.3,3.8)
        box(F,-1.4,5.3,0,2.8,1.3,1,-22)
begin('sweet_berries')
for x,y,z in [(-2,1,0),(2,1,.2),(0,-2,2)]: sphere(R,x,y,z,2.2); box(X,x-.4,y+.6,z+2.3,1,1,.3)
for s in [-1,1]: box(F,s*2.1,4,0,4.5,1.4,2,24*s)
begin('bread',-28)
box(W,0,0,0,12,4,5)
box(H,0,2,0,10.4,2,4.8)
for x in [-3.6,0,3.6]: box(D,x,2.4,0,1,1.5,5,-14)
begin('glistering_melon',-20)
box(V,0,0,0,12,2,4)
box(F,0,1,0,11,1,4)
for i in range(4): box(R,0,2+i*1.35,0,9-i*2,1.4,4)
for x in [-3,0,3]: gem(G,x,3 if x==0 else 2,2.1,1.2)
for key,m,t in [('honey_cake',H,Z),('pumpkin_pie',W,O),('baked_potato',W,U)]:
    begin(key,0,24)
    if key=='baked_potato':
        box(W,0,0,0,11,4,6)
        box(H,0,1,0,9,4,7)
        box(U,0,2.4,0,7,2,4)
        box(G,0,3.7,0,3,1,2.5)
    else:
        box(m,0,0,0,11,3.6,9)
        box(t,0,2,0,11.4,1.35,9.4)
        if key=='honey_cake':
            for x in (-3,0,3): box(R,x,3,0,1.5,1.4,1.6)
            for x in (-4,1): box(Y,x,1,4.8,1.35,2.7,.6)
        else:
            for x in (-3,0,3): box(H,x,2.8,0,1.35,.8,9.4)
            for z in (-2,2): box(H,0,2.94,z,11,.8,1.35)
for key in ['cooked_rabbit','bone','harvest_feast']:
    begin(key,-32 if key!='harvest_feast' else 0)
    box(U,0,0,0,2,10,2)
    for s in [-1,1]:
        for j in [-1,1]: box(U,s,5*j,0,2,2.5,2.5)
    if key!='bone':
        sphere(W,0,2,0,3.9)
        box(D,0,-1,0,5,2,5)
    if key=='harvest_feast':
        box(I,0,-4,0,15,1,10)
        fruit(R,-5,-1,2,1.9)
        fruit(Y,5,-1,1,2.1)
        box(V,0,-3,3,11,1,4)
for key,m in [('iron_ingot',I),('gold_ingot',G),('whetstone',S)]:
    begin(key,-14,24)
    box(m,0,0,0,12,3,6)
    box(m,0,2,0,10,1.5,5)
    if key=='whetstone': box(D,0,-1.8,0,12.4,1.25,6.3)
begin('cactus')
box(V,0,0,0,4,13,4)
for s in [-1,1]:
    box(F,s*3.2,s,0,3.3,2.4,2.4)
    box(F,s*4.5,s+1.6,0,2.4,5,2.4)
    for y in [-4,0,4]: box(H,s,y+s*.5,2.3,.5,1,.7)
box(X,0,7,0,3,1.4,3)
for key,m in [('diamond',T),('amethyst_shard',P),('frost_crystal',A),('frost_shards',B)]:
    begin(key,-24 if key!='diamond' else 0)
    if key=='diamond':
        for i in range(5): box(T,0,3-1.6*i,0,11-2*i,1.7,9-i*1.6)
        box(A,0,4.55,0,8,1.6,6)
        box(Z,-2,3,4.6,2,1.5,.4)
    else:
        box(m,0,0,0,4,10,4)
        gem(m,0,5,0,2.95)
        for s in [-1,1]:
            if key=='amethyst_shard' and s==1: continue
            box(A if m==B else m,s*3,-1,0,2.5,6+s,2.7,-s*24)
        box(Z,-1,1,2,.56,4,.42)
# Звери и насекомые
for key,m,t in [('wolf_pup',S,U),('fox',O,Z),('alpha_wolf',K,I),('cat_pet',Y,U),('bear_cub',D,H)]:
    begin(key,0,14,-28)
    bear=key=='bear_cub'
    box(m,0,0,-1.6,6.6,5.5,8)
    box(m,0,3.8,2,8,6.8,6.6)
    for s in [-1,1]:
        box(m,s*2.85,7.65,2,2,2.4 if bear else 3.5,2)
        box(X if not bear else H,s*2.85,7.7,3.1,1,1.4,.4)
        box(E,s*2.1,4,5.36,1.15,1.7,.55)
        box(Z,s*2.1-.18,4.4,5.66,.47,.5,.18)
        for z in [1,-4]:
            box(m,s*2,-3,z,2.45,3,2.4)
            box(t,s*2,-4.5,z+.28,2.5,1.4,3)
    box(t,0,2.2,5.6,4.25,2.65,2.5 if key!='cat_pet' else 1)
    box(E,0,2.98,6.85 if key!='cat_pet' else 6.1,1.65,1.1,.95)
    if not bear:
        box(m,0,1.6,-6.5,2.8,5,3)
        box(t,0,4.4,-6.5,2.8,2,3)
    if key=='alpha_wolf':
        box(R,0,.4,1,7.5,1.2,7)
        gem(G,0,.2,4.5)
        for s in [-1,1]: box(I,3.8*s,1.6,2.6,1.5,3.5,3,25*s)
    if key=='cat_pet':
        for s in [-1,0,1]: box(D,s*1.65,6.46,5.34,.87,1.38,.42)
for key,m,t in [('bee',Y,L),('bumblebee_queen',G,E),('firefly',F,C)]:
    begin(key,-10,19,-34)
    box(m,0,0,0,7,6,9)
    for z in [-3.1,.3]: box(t,0,0,z,7.2,6.2,1.5)
    for s in [-1,1]:
        box(E,s*2,.4,4.5,1.4,2,.55)
        box(Z,s*2,.8,4.82,.6,.7,.15)
        box(Q,s*4.5,3.8,-1,6.7,1,3.8,s*27)
        box(A,s*4,3.2,-3,4,.85,2,s*22)
        box(t,s*2.2,-3.6,0,1,2.8,1)
    if key=='bumblebee_queen': crown(4,1.8)
    if key=='firefly': sphere(Y,0,0,-4,3)
for key,m in [('black_widow',E),('spider_pet',C)]:
    begin(key,0,28)
    sphere(m,0,1,-1.9,3.7)
    box(m,0,0,2.8,6,4.6,4)
    for s in [-1,1]:
        for i in range(4):
            z=-4+i*2.4
            x=6+(i in [1,2])
            bar(m,2*s,0,x*s,1.5,z,1.05,1)
            bar(m,x*s,1.5,(x+1)*s,-2.8,z,1,1)
        box(R if m==E else X,1.65*s,.5,4.97,1.2,1.25,.4)
        box(U,1*s,-2,4.8,.7,1.8,.7)
    if m==E: box(R,0,4.78,-1.9,2.2,.3,2.2)
begin('frog_pet')
box(V,0,0,0,9,5,7)
box(F,0,1,2,10,3.5,6)
box(U,0,-.8,4.6,8,1.4,1.5)
for s in [-1,1]:
    box(F,3*s,3.6,2.5,3.5,3,3.5)
    box(Z,3*s,3.8,4.35,2.35,2,.4)
    box(E,3*s,3.8,4.6,1.3,1.5,.4)
    box(V,5*s,-1.5,-1,3.8,3.2,6.5)
    box(F,4*s,-2.75,2,3.2,1.25,5.2)
begin('hunting_bird')
box(D,0,0,0,6,8,5)
box(U,0,4,1,6.6,5,5)
box(Y,0,3.6,4,2.8,1.7,2.5)
for s in [-1,1]:
    box(E,1.9*s,4.7,3.55,1.1,1,.45)
    box(W,5*s,1,0,5,4.6,2.5,24*s)
    for i in range(3): box(D,(6.8+i)*s,i*1.5,0,5,1.4,2,30*s)
    box(Y,s*1.8,-4.2,1,1.5,1.8,3)
for key,m in [('beehive',W),('royal_hive',G)]:
    begin(key)
    for i in range(-2,3):
        w=12-2*abs(i)
        box(m,0,i*2,0,w,1.65,w)
        box(D,0,i*2-1,0,w-.5,.58,w-.5)
    box(E,0,-1,5.8,3.4,3,1.4)
    box(H,0,-2.6,6,5,.65,2.6)
    if key=='royal_hive': crown(5.4)
# Магические предметы и походное снаряжение
begin('swarm_crown',0,23)
crown(0)
for s in [-1,1]: box(G,s*4,1,0,1.25,3,6)
begin('totem')
box(G,0,4,0,7,6,5)
box(G,0,-2,0,4.5,6,3)
box(T,0,-4,0,5,1,4)
for s in [-1,1]:
    box(V,1.7*s,4,2.6,1.5,1,.5)
    box(Y,4*s,.4,0,6,2,2,26*s)
    box(G,s,-6,0,1.5,3,2)
box(H,0,3,3,1.4,3,1.3)
for key,m,t in [('ender_pearl',V,T),('heart_of_sea',B,T),('snowball',Z,A),('elemental_orb',P,O),('wind_charge',Q,I)]:
    begin(key)
    sphere(m,0,0,0,4.5)
    if key in ['heart_of_sea','ender_pearl']: gem(t,0,0,4.5,4.6)
    if key in ['elemental_orb','wind_charge']:
        box(t,0,0,0,12,1,10,28)
        box(G if m==P else A,0,0,0,11.8,.95,10.3,-29)
    box(Z,-1.75,2,4.67,1.55,1.35,.35)
    if key=='snowball': sphere(A,3,-2,2,2.8)
for key,m in [('compass',I),('clock',G)]:
    begin(key,0,18,-16)
    for r in [0,90]:
        box(m,0,0,0,10,7,3,r)
        box(K if m==I else B,0,0,1.5,8.3,6,1,r)
    if key=='compass':
        for s in [-1,1]: box(R if s==1 else Z,1*s,s*1.55,2.27,1.3,3.8,.6,-34)
    else:
        bar(U,0,0,0,3,2.2,.7,.5)
        bar(U,0,0,2,-1,2.2,.7,.5)
        box(G,0,5.6,0,3,1.5,2)
    gem(m,0,0,2.5,1.45)
begin('echo_horn',-28)
for i in range(6):
    box(H if i not in (0,4) else G,.22*i*i,i*1.85,0,2+i*.75,2.95,2+i*.7,-i*8)
box(D,6,10.3,0,4,.4,4,-40)
for key,m,t in [('war_banner',R,I),('royal_standard',B,G)]:
    begin(key)
    box(D,-4,0,0,1,16,1)
    box(t,.25,6,0,10.5,1,1.2)
    box(m,.5,2,0,8,7.9,.7)
    for s in [-1,1]: box(m,.5+s*2,-2.9,0,3.7,2.4,.7)
    gem(t,.5,2,.6,3.4)
    box(t,-4,8,0,1.3,1.3,1.3,45)
begin('picnic_basket',0,20)
pouch(0,0,0,12,6,W,H)
for s in [-1,1]:
    bar(D,s*5,3,s*3,7,0,1,1)
    box(R,s*3,3,1,2,1,3.7)
box(D,0,7,0,6,1,1)
begin('spyglass',-44)
box(W,0,0,0,3,12,3)
box(D,0,3,0,4,6,4)
for y in [-5.7,.3,6]: box(G,0,y,0,4.4,1.35,4.4)
box(A,0,6.8,0,3.7,.5,3.7)
begin('field_anvil')
for y,w,h in [(-4,10,2),(-2,7,2),(0,5,3),(2,9,2),(3.8,14,2)]:
    box(K if y<3 else S,0,y,0,w,h,6)
box(S,-7.7,4.1,0,2.4,1.45,4)
begin('rune_stone')
box(S,0,0,0,8,10,5)
box(K,0,-4.5,0,9,2,6)
box(S,0,5,0,6,1.4,4)
for (x,y,u,v) in [(0,-3,0,4),(0,4,2,2),(2,2,-2,-1),(-2,2,2,-2)]: bar(T,x,y,u,v,2.65,.72,.44)
for key,m,t in [('spellbook',P,T),('inferno_tome',R,Y)]:
    begin(key,-15)
    box(U,0,0,0,9,11,3.2)
    for z in [-2,2]: box(m,0,0,z,10,12,1)
    box(D,-4.5,0,0,1.5,12,5.2)
    for s in [-1,1]: box(G,4,s*5,0,2.4,2,5.4)
    if key=='spellbook': gem(t,.5,0,2.6,4)
    else: flames(.5,-.4,2.55,R,Y)
begin('campfire')
for s in [-1,1]:
    box(D,0,-3,2.5*s,13,2.3,2.5)
    box(W,4*s,-1,0,2.4,2,8)
    flames(s*1.5,1.7,0)
flames(0,3,-.4)
for key,m,t in [('soul_lantern',T,K),('lava_flask',O,I),('smoker',S,D)]:
    begin(key)
    box(m,0,0,0,7,7,7)
    for y in [-3.6,3.6]: box(t,0,y,0,8,1.5,8)
    if key=='lava_flask':
        box(Y,0,4.4,0,6.4,.65,6.4)
        for s in [-1,1]: box(K,s*4,4.5,0,.75,5,1)
        box(K,0,7,0,8.6,1,1)
    else:
        box(K,0,4.6,0,5,1,5)
        if key=='smoker':
            box(K,0,6,0,3,2,3)
            box(D,-4.5,0,0,2.4,6,4,18)
        else:
            for x in [-1,1]:
                for z in [-1,1]: box(t,x*3.5,0,z*3.5,1,7,1)
            box(I,0,6.4,0,2.4,2.4,1,45)
            box(A,0,0,3.6,2.6,4,.3)
for key,m,t in [('arrow_bundle',S,U),('tipped_arrows',V,F),('huntress_arrows',G,B),('hunter_quiver',I,V)]:
    begin(key,-35)
    for i in [-1,0,1]: arrow(2.2*i,abs(i)*-.8,m,t)
    if key=='hunter_quiver': pouch(0,-3,.5,8,8,D,W)
    else:
        for y in [-1,1]: box(L,0,y,0,6.4,1,2)
        box(t,0,0,1,1.5,1.6,.6)
begin('fletching_kit',-30)
box(D,0,0,0,.8,14,.8)
for s in [-1,1]:
    for j in range(5): box(Q if j>1 else I,1.6*s,j*1.85-3,0,3.6,.95,1,27*s)
begin('hunting_net',-20)
grip(-5,6)
for s in [-1,1]:
    box(W,s*4,2,0,.95,9,1)
    box(D,0,2+s*4,0,8,.95,1)
for x in [-2,0,2]:
    box(H,x,2,0,.35,8,.5)
    box(H,0,x+2,0,8,.35,.55)
begin('signal_rocket',-34)
box(W,0,-4,0,.9,8,.9)
box(U,0,2,0,4,8,4)
for y in [0,3]: box(R,0,y,0,4.1,1.3,4.1)
for j in range(3): box(R,0,6+j,0,6-j*2,1.4,6-j*2)
# Рыбалка
for key,m,t in [('river_rod',W,R),('tide_rod',B,T)]:
    begin(key,-18)
    grip(-6,5)
    box(m,0,1,0,1.1,10,1.1)
    bar(m,0,6,2.5,9,0,1,1)
    bar(m,2.5,9,6.5,9,0,.85,.85)
    box(G,1,-3,1,2.95,2.95,1.7)
    gem(t,1,-3,2)
    box(U,6.5,3,0,.36,12,.36)
    box(Z,6.5,0,0,2,3,2)
    box(t,6.5,.8,0,2.2,1.7,2.2)
    box(I,5.6,-3.2,0,2.4,.6,.6)
    box(I,4.65,-2.6,0,.6,1.4,.6)
for key,m,t in [('frost_cod',B,A),('amber_trout',O,G)]:
    begin(key,16)
    box(m,0,0,0,10,5,4)
    box(t,1,0,0,10,3,4.4)
    box(U,1,-2,0,8,1.3,4.2)
    for s in [-1,1]:
        box(m,-6,s*1.2,0,4,2.4,2,-s*28)
        box(E,4,.55,s*2.35,1.25,1.25,.5)
        box(t,-.6,-1.5,s*2.5,2.7,1.4,.8,30)
    box(m,-1,3,0,3,1.2,1.5)
begin('moon_shell',0,21)
box(P,0,-2,0,11,2,7)
box(X,0,-1,0,9,1.1,6)
for i in range(-3,4):
    a=math.radians(i*21)
    bar(X if i%2 else P,0,-1,6*math.sin(a),6*math.cos(a),-3,2,1.7)
sphere(Q,0,1.7,1.8,2.85)
box(Z,-1,2.8,4.7,1,1,.3)
begin('storm_eel',10)
for x,y,k in [(-6,-1,2),(-4,-2,2.6),(-2,-1,3),(0,1,3.35),(2,2,3.6),(5,1,4.3)]:
    box(B,x,y,0,k,k,k)
    if x<5: box(Y,x,y,k/2,k,.85,.36,24)
for s in [-1,1]: box(G,5.8,1.55,s*2.25,1.2,1.2,.45)
box(Y,3.5,4,0,1.45,3,1,-36)
begin('fisher_soup',0,26)
for i in range(3): box(W if i!=2 else D,0,2*i,0,7+i*2,2,7+i*2)
box(Y,0,5,0,9,.5,9)
for x,z,m in [(-2,1,A),(2,1,F),(-1,-2,U),(2,-2,R)]: box(m,x,5.5,z,1.8,1.1,1.7)
bar(H,3,5,6,10,-2,1.1,1.2)
assert models.keys()==items.keys(), items.keys()-models.keys()
# Отдельный набор интерфейса. Он не должен попадать в пул предметов или рецепты.
interface = {}
def control(key, name, pitch=14, yaw=-20, roll=0, aliases=()):
    global parts
    assert key not in models
    parts=[]
    models[key]={'view':[pitch,yaw,roll],'blocks':parts}
    interface[key]={'name':name, 'category':'UI', 'rarity':'UI', 'textures':[key,*aliases]}

# Две толстые стрелки сохраняют просвет даже при отрисовке в маленьком слоте.
control('ui_reroll','Обновить',11,-13,0,('tile_reroll','tile_reroll_l','menu_reroll'))
for sign,mat in [(1,G),(-1,T)]:
    def turn(x,y,w,h):
        box(mat,x*sign,y*sign,0,w,h,2.4)
    turn(-5.9,1.3,2.7,3.8)
    turn(-4.75,3.45,3,2.7)
    turn(-3.2,4.7,2.8,2.6)
    turn(-.1,5.3,5.2,2.8)
    for i in range(4): turn(2.15+i*1.25,5.25,1.58,7.6-2*i)

control('ui_craft','Крафт',19,-23,0,('tile_recipes','tile_recipes_l'))
box(K,0,-4,0,10,1.9,6.6)
box(S,0,-2.65,0,8,1.2,5.5)
box(K,0,-1.1,0,5.6,2.5,4.4)
box(S,0,1.2,0,8.2,2.55,5.7)
box(S,0,2.5,0,11.8,1.8,6)
box(I,-.6,3.9,0,14.4,1.6,6.4)
box(I,-8.5,4.1,0,1.7,1.12,3.6)
box(G,0,1.15,3.05,2.1,2.1,.65,45)

control('tile_banish','Изгнание',11,-16,0,('tile_banish_l',))
for m,z,d,w in [(K,-.4,3.6,13),(I,1.5,1.7,12),(E,2.48,1,9.3)]:
    box(m,0,0,z,w,w*.64,d)
    box(m,0,0,z,w*.64,w,d)
box(R,0,0,3.15,13,2.95,1.54,-45)
box(X,0,.57,3.96,11,.5,.21,-45)

control('ui_hand','Выкуп',12,-21)
# Кошель с монетой отмечает пустую кнопку. При продаже игра подставит иконку вещи.
box(B,0,-1.7,0,10.4,7.2,6.7)
box(B,0,-1.9,0,12.5,4.8,5.1)
box(K,0,-5,0,8.5,1.5,6.6)
box(A,0,2.1,0,7.7,2.1,5.7)
box(D,0,3.25,0,8.2,1.85,5.8)
box(B,0,4.84,0,8.9,1.9,5.1)
for s in (-1,1): box(A,s*3.4,5.56,0,2.3,1.6,4.7,18*s)
box(Y,0,-1.43,3.55,5.8,3.9,1.3)
box(G,0,-1.43,3.58,3.9,5.8,1.3)
box(U,0,-1.42,4.34,1,3.5,.4)

control('tile_check','Куплено',12,-17,0,('tile_check_l',))
bar(V,-6,0,-2,-4,-.4,3.5,2)
bar(V,-2,-4,6,5,-.4,3.5,2)
bar(F,-6,.4,-2,-3.6,.6,3,1.8)
bar(F,-2,-3.6,6,5.4,.6,3,1.8)

control('ui_gold','Монеты',22,-24)
for x,y,z in [(-2,-3,-1),(-2,-1,-1),(-2,1,-1),(3,-3,2)]:
    box(Y,x,y,z,8,1.65,5.5)
    box(G,x,y,z,5.5,1.75,8)
    box(G,x,y+.8,z,7,.35,5)
    box(U,x,y+.93,z,1.1,.32,4)

control('ui_shop','Магазин',15,-23)
box(D,0,-3,0,13,5.8,8)
box(W,0,.1,0,14,1.6,8.9)
for s in (-1,1):
    box(H,s*5.7,2.2,-2.5,1.4,6,1.4)
    box(G,s*4,-3,4,.9,3.6,.6)
for i in range(-2,3):
    shade=R if i%2==0 else U
    box(shade,i*3,5.8,0,3,2.2,9)
    box(shade,i*3,4.7,4.6,3,2.8,1.6)

control('ui_backpack','Рюкзак')
pouch(0,0,0,10,11,D,W)
box(H,0,6,0,5,1.35,1.3)
for s in (-1,1):
    box(L,s*2,5,0,1.2,2,1.2)
    pouch(s*6.4,-1,0,3.2,5,W,H)
pouch(0,-2.9,2,7.6,4.3,V,D)

control('ui_battle','В бой',10,-12)
for s in (-1,1):
    def crossed(m,x,y,w,h,d):
        angle=math.radians(s*43)
        box(m,x*math.cos(angle)-y*math.sin(angle),x*math.sin(angle)+y*math.cos(angle),s*1.4,w,h,d,s*43)
    crossed(D,0,-5.7,1.6,4,1.5)
    crossed(G,0,-3.7,5.6,1.25,2)
    crossed(I,0,1.9,2.25,10,1.5)
    crossed(Z,0,7.45,1.3,1.2,1.2)

control('ui_heart','Жизни',12,-14,0,('tile_heart','tile_heart_l','menu_lives'))
for s in [-1,1]: box(R,3*s,4,0,4.5,3.2,3.1)
for i,w in enumerate([14,14,11,8,5,2]): box(R,0,2.5-i*1.8,0,w,1.88,3.6)
box(X,-4.4,2.6,1.85,2.4,2,.4)
box(U,-3.8,3.7,1.72,1.4,1.4,.5)

control('ui_trophy','Победы',12,-20,0,('tile_trophy','tile_trophy_l'))
box(D,0,-6,0,9,2.3,6)
box(Y,0,-4.5,0,6,1.5,4)
box(G,0,-3,0,2.5,4,2.5)
for s in (-1,1):
    box(Y,5*s,4.6,0,5,1.5,1.7)
    box(Y,6.8*s,2.9,0,1.55,4,1.7)
    bar(Y,6.8*s,1.5,3*s,0,0,1.4,1.7)
box(Y,0,-.35,0,6,2,5)
box(G,0,2.6,0,9,5,6)
box(U,0,5.35,0,10,1.3,7)
gem(T,0,2.5,3.2,2.7)

control('ui_gem','Самоцветы',16,-18,0,('tile_gems','tile_gems_l','menu_gem'))
for i in range(5): box(T,0,3-1.95*i,0,13-2.5*i,2,9-i*1.65)
box(F,0,4.7,0,9,1.55,6)
box(Q,-3,3,4.6,2.8,1.65,.42)
(src.parent/'interface.json').write_text(json.dumps(interface,ensure_ascii=False,indent=2))

# При пересечении блоков оставляем между параллельными гранями микроскопический
# перепад глубины. Иначе при вращении пиксели двух материалов будут мерцать.
def separate_faces(parts):
    occupied={}
    for part in parts:
        a=math.radians(part[7])
        axes=[(math.cos(a),math.sin(a),0),(-math.sin(a),math.cos(a),0),(0,0,1)]
        for idx,axis in enumerate(axes):
            center=sum(k*n for k,n in zip(part[1:4],axis))
            for sign in (-1,1):
                key=tuple(round(n*sign,5) for n in axis)
                depths=occupied.setdefault(key,[])
                while any(abs(sign*center+part[idx+4]*.5-d)<.001 for d in depths):
                    part[idx+4]+=.004
                depths.append(sign*center+part[idx+4]*.5)
for key, model in models.items():
    if key!='wooden_sword': separate_faces(model['blocks'])
    for part in model['blocks']:
        for i,v in enumerate(part):
            if isinstance(v,float): part[i]=round(v,5)
(src/'parts.json').write_text(json.dumps({'palette':palette,'models':models},ensure_ascii=False,indent=1))
(src.parent/'catalog.json').write_text(json.dumps(items,ensure_ascii=False,indent=2))
print(len(models),'models,',sum(len(m['blocks']) for m in models.values()),'parts')
