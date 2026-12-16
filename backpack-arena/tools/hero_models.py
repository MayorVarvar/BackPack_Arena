"""BackpackArena · игровые модели и позы. Запуск из корня: python tools/hero_models.py resourcepack

Координаты центров деталей относительно оси героя: +Z вперёд, Y от -12 (ступни).
Одинаковые материалы и места крепления во всех позах нужны и для анимации лагеря.
"""
import json
import math
import random
import sys
from pathlib import Path

from svg2png import png

TEX = 256
SIDES = ('south', 'north', 'east', 'west', 'up', 'down')
# Цвет основы, тип фактуры. По 16×16 пикселей на материал с защитным краем от соседних плиток.
SWATCHES = """
ink 1a1928
coal 283042 metal
iron 4b5c77 metal
steel 819cb6 metal
silver bedeef metal
pearl f1faff metal
bronze 92502c metal
copper d1803e metal
brass eba73d metal
gold ffda69 metal
shine fff0a6 light
root 352433
bark 583027 wood
wood 94502f wood
leather 753a28 leather
tan b76b3f leather
oat e5a558 leather
walnut 502626 hair
beard 7b3b22 hair
hairlit b65c32 hair
auburn 9e2820 hair
ginger ee5024 hair
cider ff8932 hair
mahogany 391c27 hair
russet 713534 hair
skin d58a5f skin
fair f5ba8e skin
light ffcea0 skin
rose c76156
lip 9f4245
eye fff3e1 light
sea 1f7e9f
ice 68efff gem
frost ccffff light
cobalt 173057 cloth
denim 22539d cloth
blue 3382d9 cloth
azure 4acaff gem
navy 172342 cloth
wine 681a32 cloth
scarlet b92d30 cloth
flame ff7321 gem
sun ffd02d light
core fffeb9 light
plum 391d40 cloth
amethyst 632651 cloth
berry 902751 cloth
ember e54b28 cloth
velvet 42152a cloth
jungle 0b3436 cloth
pine 116054 cloth
leaf 24905a cloth
spring 67b845 cloth
lime b6eb5b gem
jade 29e9ae gem
sage 8ad0a0 cloth
hemp 997041 weave
straw d59844 weave
wheat f4c462 weave
cream ffe2a1 weave
linen e8c899 cloth
ivory fceac2 cloth
choc 43242a leather
umber 7c4121 leather
marigold e78818 cloth
honey ffb420 gem
wax ffe249 gem
mesh 433846 chain
mail 687b92 chain
teal 18566a cloth
"""
MATS = [line.split() for line in SWATCHES.strip().splitlines()]
TILES = {row[0]: i for i, row in enumerate(MATS)}


def atlas():
    tile = 16
    pixels = [[(31, 30, 42, 255)] * TEX for _ in range(TEX)]
    rng = random.Random(42)
    for i, (name, value, *kind) in enumerate(MATS):
        mat = kind[0] if kind else 'plain'
        rgb = tuple(bytes.fromhex(value))
        bands = [rng.uniform(-.07, .07) for _ in range(tile)]
        for y in range(tile):
            for x in range(tile):
                # Один пиксель по краям плитки дублирует край материала для фильтрации вдалеке.
                u, v = max(0, min(13, x-1)), max(0, min(13, y-1))
                high = v == 0 or u == 0
                low = v == 13 or u == 13
                d = rng.uniform(-.034, .034) + .075 - .012*v
                if mat == 'metal':
                    d += (.15 if high else -.21 if low else 0)
                    d += .13 if (u+v//2)%14 in (3, 4, 5) else -.1 if 8 <= u+v//2 <= 10 else 0
                elif mat in ('wood', 'hair'):
                    d += bands[u]*1.6 + (.1 if u in (2, 8) and v < 9 else 0)
                elif mat == 'gem':
                    d += (.2 if u+v < 10 else -.1) + (.17 if high else -.2 if low else 0)
                elif mat == 'weave':
                    d += .06 if (v//2 + u//3)%2 else -.06
                elif mat == 'chain':
                    d += (.21 if v%4 < 2 else -.27) if (u+2*(v//4))%4 < 2 else -.02
                elif mat == 'cloth':
                    d += bands[u//2] + (.10 if high else -.16 if low else 0)
                elif mat in ('leather', 'skin'):
                    d += .08 if high else -.115 if low else 0
                elif mat == 'light':
                    d = 0
                pixels[16*(i//16)+y][16*(i%16)+x] = tuple(
                    min(255, max(0, round(ch*(1+d)))) for ch in rgb) + (255,)
    return png(TEX, TEX, pixels)


def tile_uv(color):
    i = TILES[color]
    x, y = i%16, i//16
    return [x+.0625, y+.0625, x+.9375, y+.9375]


class Hero:
    def __init__(self, hero, pose):
        self.hero, self.pose = hero, pose
        self.key = 'model_' + hero
        self.elements = []
        self.bone = 'body'
        self.offset = (0, 0, 0)
        self.hands = {}

    def on(self, bone, offset=(0, 0, 0)):
        self.bone = bone
        self.offset = offset

    def hand(self, sign):
        self.on('arm_l' if sign < 0 else 'arm_r', self.hands[sign])

    def box(self, x, y, z, w, h, d, color, angle=0, axis='z', **faces):
        ox, oy, oz = self.offset
        center = (8+x+ox, y+oy, 8+z+oz)
        dims = (w, h, d)
        assert min(dims) > 0
        def corner(sign):
            return [round(a+sign*b*.5, 4) for a,b in zip(center, dims)]
        obj = {'name': self.bone, 'from': corner(-1), 'to': corner(1),
               'faces': {s: {'texture': '#0', 'uv': tile_uv(faces.get(s, color))} for s in SIDES}}
        if angle:
            assert angle in (-45, -22.5, 22.5, 45)
            obj['rotation'] = {'origin': [round(n, 4) for n in center], 'axis': axis, 'angle': angle}
        if color in ('core','ice','frost','flame','sun','shine','jade','lime','wax','azure'):
            obj['light_emission'] = 13
        assert min(obj['from']) >= -16 and max(obj['to']) <= 32, (self.key, obj)
        self.elements.append(obj)

    def jewel(self, x, y, z, size, gem='ice', edge='gold'):
        self.box(x,y,z, size,size,.48, edge,45)
        self.box(x,y,z+.25, size*.64,size*.64,.38, gem,45)
        if size > 1.45:
            self.box(x-.12*size,y+.13*size,z+.48,.38,.38,.13,'eye')

    def save(self, pack, texture):
        loc = 'backpackarena:item/' + self.key
        name = self.key + ('_'+self.pose if self.pose else '')
        if not self.pose:
            (pack/'textures/item'/(self.key+'.png')).write_bytes(texture)
        assets = {'models/item': {'textures': {'0':loc, 'particle':loc}, 'elements':self.elements},
                  'items': {'model': {'type':'minecraft:model', 'model':'backpackarena:item/'+name}}}
        for path, obj in assets.items():
            (pack/path/(name+'.json')).write_text(json.dumps(obj, separators=(',',':'))+'\n', encoding='utf-8')
        print(name, len(self.elements), 'деталей')


def face(m, iris, hair, male=False, beard=False):
    m.on('head')
    b = m.box
    tone = 'fair' if male else 'light'
    b(0,16,.0,7.9,7.65,7.5,hair)
    b(0,15.46,2.38,7.55,6.65,3.52,tone)
    for s in (-1,1):
        b(3.84*s,15.08,1.15,.85,1.7,1.2,'skin')
        b(2.07*s,15.91,4.16,2.27,1.66,.25,'ink')
        b(2*s,15.73,4.315,1.93,1.24,.15,'eye')
        b(1.7*s,15.76,4.43,1.12,1.39,.14,'ink')
        b(1.7*s,15.47,4.515,.99,.73,.11,iris)
        b(1.91*s,16.08,4.57,.42,.46,.12,'eye')
        b(s*2.08,17.04,4.26,2.32,.48,.41,hair,22.5*s if male else 0)
        if not male:
            b(3.14*s,16.49,4.31,.53,.52,.33,'ink')
            b(2.56*s,14.57,4.22,1.1,.38,.21,'skin')
    b(0,14.69,4.22,1.17 if male else .71,.74 if male else .48,.56 if male else .29,'skin')
    b(0,13.55,4.21,1.56,.36,.25,'lip')
    if beard:
        for s in (-1,1):
            b(3.33*s,13.92,3.47,1.24,2.54,1.91,hair)
            b(2.27*s,12.67,4.0,1.4,2.7,1.45,'beard')
            b(1.19*s,13.68,4.87,2.48,.9,.95,'hairlit',-22.5*s)
        b(0,12.02,4.43,3.04,1.93,1.38,hair)
        b(0,11.38,4.47,1.95,1.53,1.46,'beard')


def outfit(m, coat, trim, pants, boots, metal):
    b = m.box
    for s in (-1,1):
        m.on('leg_l' if s < 0 else 'leg_r', (2.24*s,0,-.7*s))
        b(0,-3.17,0,3.92,7.58,4.25,pants)
        b(0,-8.12,0,4.1,5.75,4.58,boots)
        b(0,-6.14,0,4.34,1.0,4.83,trim)
        b(0,-10.51,.59,4.26,2.19,5.9,boots)
        b(0,-11.54,.6,4.48,.92,6.07,'ink')
        b(0,-9.6,2.68,4.22,.9,1.62,metal)
        b(0,-6.95,2.42,2.6,1.81,.69,metal)
        b(0,-6.66,2.82,1.14,.36,.18,trim)
    m.on('body')
    b(0,6.2,0,8.48,11.72,5.42,coat)
    b(0,11.83,.08,7.69,1.32,6.02,trim)
    b(0,1.49,0,8.92,1.96,5.92,'choc')
    b(0,1.61,3.02,2.52,1.88,.5,'brass')
    b(0,1.61,3.36,1.41,.84,.29,'choc')
    for s in (-1,1):
        b(2.4*s,1.52,3,.43,1.92,.31,trim)
    b(-3.92,1.04,2.97,1.99,2.18,1.23,'leather')
    b(-3.92,1.65,3.67,2.18,.92,.51,'tan')
    b(-3.92,1.14,3.94,.56,.58,.23,'gold')


def arms(m, sleeve, glove, guard, edge, pauldron, hand_color=None):
    b = m.box
    for s in (-1,1):
        casting = m.pose == 'cast'
        strike = m.pose == 'strike'
        active = strike and (s > 0 or m.hero == 'silva')
        y,z = (6.2,8.2) if active else (7.94,8.6) if casting else (2.32,3.58)
        if strike and not active: y,z = 3.65,4.68
        if m.hero == 'silva' and strike and s < 0: y,z = 7.3,4.15
        x = s*(7.04 if casting else 6.62)
        # Плечо, локоть, перчатка и всё закреплённое снаряжение двигаются вместе.
        m.on('arm_l' if s < 0 else 'arm_r')
        b(6.43*s,9.44,0,3.97,5.44,4.65,sleeve)
        b(6.49*s,10.64,.1,4.93,3.58,5.73,pauldron)
        b(6.49*s,9.17,.1,5.12,.93,6.01,edge)
        b(6.63*s,11.94,.1,3.79,1.74,4.94,pauldron)
        b(6.53*s,10.84,3.06,1.19,1.19,.47,edge,45)
        if active or casting:
            b(x,8.21,2.74,3.9,3.94,5.61,sleeve)
            b(x,(8.21+y)/2,z-2.53,4.19,4.33,4.58,guard,22.5 if y<7 else 0,'x')
            b(x,y+.22,z-1.42,4.28,4.36,1.15,edge)
        else:
            b(x,6.32,.55,3.75,4.28,4.26,sleeve)
            b(x,4.71,1.94,4.22,4.83,4.49,guard,-22.5,'x')
            b(x,y+1.1,z-.91,4.45,1.13,4.62,edge,-22.5,'x')
        m.hands[s] = (x,y,z)
        m.hand(s)
        b(0,0,0,3.36,3.05,3.43,glove)
        b(-s*1.49,.22,.57,1.2,1.62,1.84,hand_color or glove)
        b(0,.27,1.49,3.41,1.24,.82,hand_color or glove)


def bastion(m):
    b = m.box
    outfit(m,'cobalt','brass','mail','iron','steel')
    # Синий табард между пластинами. Медальон и окантовка повторяются на щите.
    b(0,-2.14,2.88,5.25,5.63,.69,'denim')
    b(0,-4.58,2.92,5.43,.74,.79,'gold')
    b(0,-2.38,3.34,1.2,3.3,.28,'blue')
    for s in (-1,1):
        b(s*2.7,-1.45,-3.15,5.4,17.1,1.08,'denim')
        b(s*4.99,-1.27,-3.17,.82,17.0,1.2,'brass')
        b(s*3.13,4.87,2.72,2.05,4.55,.97,'mail')
    for i in range(3):
        b(0,3.25+1.12*i,2.96,6.12+i*.42,1.27,.79,'iron',up='silver',south='steel')
        b(0,2.79+1.12*i,3.4,6.2+i*.42,.26,.23,'iron')
    b(0,8.48,2.87,8.98,4.76,1.98,'steel',up='pearl')
    b(0,9.37,3.82,8.29,1.84,.84,'denim')
    for s in (-1,1):
        b(2.49*s,8.39,4.34,4.21,.95,.46,'gold',s*22.5)
        b(3.38*s,10.06,4.29,.62,.62,.34,'gold')
    m.jewel(0,8.31,4.48,2.27,'azure')
    arms(m,'mail','choc','iron','brass','steel','leather')
    face(m,'azure','walnut',True,True)
    # Шлем, нащёчники, чеканные заклёпки и гребень из синего конского волоса.
    b(0,19.65,-.08,9.49,3.21,9.49,'steel',up='silver')
    b(0,21.14,-.27,8.17,.96,8.26,'silver')
    b(0,18.05,0,9.74,1.18,9.82,'iron')
    b(0,17.77,.06,9.91,.54,9.96,'gold')
    b(0,15.11,-3.85,9.08,5.33,1.61,'iron')
    b(0,19.72,4.81,1.6,3.18,.74,'brass')
    m.jewel(0,18.26,5.03,1.57,'azure')
    for s in (-1,1):
        b(4.09*s,15.19,-.29,1.51,5.4,8.01,'steel')
        b(4.03*s,14.73,3.86,1.65,4.85,1.59,'steel')
        b(4.02*s,12.72,3.86,1.83,.83,1.77,'brass')
        b(4.86*s,16.05,.72,.68,2.99,2.99,'iron',45,'x')
        b(5.28*s,16.05,.72,.51,1.62,1.62,'gold',45,'x')
        for q in (1.72,3.46):
            b(q*s,18.68,4.91,.6,.62,.52,'shine')
    b(0,21.81,0,2.7,1.18,7.82,'brass')
    b(0,22.94,-1.55,2.12,2.4,8.62,'denim',up='azure')
    b(0,24.02,-2.75,1.61,1.47,6.86,'blue')
    b(0,22.1,-6.47,1.85,3.67,2.32,'denim',22.5,'x')
    # Закруглённый щит с шипом и звездой. Координаты отсчитываются от перчатки.
    m.hand(-1)
    b(-.46,1.09,2.41,9.52,10.9,1.36,'iron')
    b(-.46,1.22,3.04,8.55,10.32,.89,'denim')
    for i in range(3):
        b(-.46,-4.34-i,2.58,7.46-2*i,1.54,1.44,'brass',south='gold')
    for s in (-1,1):
        b(-.46+4.49*s,1.22,3.18,.91,10.48,1.21,'gold')
        b(-.46+3.46*s,1.24,3.51,.59,9.14,.36,'blue')
        for y in (5.06,-2.47):
            b(-.46+3.43*s,y,3.85,.56,.58,.35,'shine')
    b(-.46,6.64,3.13,9.74,.94,1.39,'gold')
    b(-.46,1.03,3.65,1.36,9.99,.53,'gold')
    b(-.46,1.87,3.68,7.51,1.19,.47,'gold')
    m.jewel(-.46,1.87,4.06,3.34,'ice','silver')
    m.hand(1)
    # Клинок меняет направление в момент выпада.
    b(0,0,1.46,1.23,1.57,5.69,'leather')
    b(0,.01,4.01,5.64,1.34,1.4,'gold')
    m.jewel(0,.94,4.24,1.23,'ice')
    tilt = 0 if m.pose == 'strike' else -45 if m.pose == 'cast' else -22.5

    for start,length,width,depth,mat in [(0,8.05,2.49,.94,'pearl'),(8.05,1.97,1.46,.92,'silver'),
                                           (10.02,1.21,.7,.76,'pearl'),(0,7.3,.78,1.05,'steel')]:
        u = start+length*.5
        a = math.radians(tilt)
        b(0,-u*math.sin(a),4.34+u*math.cos(a),width,depth,length,mat,tilt,'x')



def elma(m):
    b = m.box
    outfit(m,'berry','gold','velvet','plum','scarlet')
    # Платье из отдельных, расширяющихся к низу ярусов. Спереди остаётся виден шаг.
    b(0,0,-2.36,9.91,20.78,2.38,'velvet')
    b(0,-5.34,-1.62,10.48,10.26,3.98,'plum')
    b(0,-10.07,-1.62,10.78,1.05,4.14,'ember')
    b(0,-3.68,3.01,4.74,8.61,.71,'scarlet')
    b(0,-7.77,3.36,3.43,1.23,.32,'brass')
    for s in (-1,1):
        for i in range(3):
            b(s*(3.25+.81*i),-1.42-3.18*i,.18,2.99,3.53,6.42,'berry' if i%2 else 'wine')
            b(s*(2.04+.81*i),-1.46-3.18*i,3.54,.72,3.36,.41,'gold')
        b(s*4.86,-9.22,.19,3.28,.94,6.65,'gold')
        b(s*1.94,8.32,2.84,1.9,6.77,1.12,'ember',-22.5*s)
        b(s*1.31,7.99,3.41,.56,6.98,.42,'gold',-22.5*s)
    m.jewel(0,8.57,3.77,1.94,'ice')
    for y in (5.34,4.12,2.99):
        b(0,y,2.96,.79,.69,.36,'brass',45)
    m.jewel(0,-1.34,3.56,1.76,'flame')
    arms(m,'scarlet','plum','berry','gold','wine','light')
    for s in (-1,1):
        m.hand(s)
        b(0,1.11,1.31,3.52,.53,1.28,'brass')
        m.jewel(0,.61,1.86,1.14,'ice' if s>0 else 'flame')
    face(m,'sea','auburn')
    b(0,12.68,-3.5,9.14,11.02,2.14,'ginger')
    for s in (-1,1):
        b(s*3.96,15.78,.11,1.53,7.35,7.36,'ginger')
        b(s*4.27,12.32,-2.77,1.55,9.88,3.21,'auburn')
        b(s*3.74,15.22,4.02,1.24,6.56,1.52,'ginger')
        b(s*3.84,14.55,4.77,.57,4.73,.34,'cider')
        b(s*3.93,11.94,4.32,1.65,1.08,1.65,'gold')
        b(s*3.97,10.58,4.21,1.12,1.79,1.19,'ginger')
        b(s*4.88,15.76,1.6,.57,2.31,.53,'gold')
        b(s*4.88,14.29,1.61,.88,1.08,1.08,'ice',45,'x')
    for x,y,w in [(-2.51,18.19,2.32),(-.74,18.51,1.45),(1.05,18.15,2.36),(2.6,17.92,1.18)]:
        b(x,y,4.14,w,1.89,1.07,'ginger')
    b(-1.27,18.44,4.58,2.37,.57,.45,'cider')
    # Загнутая шляпа мага. Поля тонкие, чтобы глаза были видны во время выпада.
    b(0,19.65,-.25,14.58,.81,12.73,'plum')
    b(0,20.13,-.25,14.78,.36,12.91,'brass')
    b(0,20.67,-.27,12.61,.77,11.53,'amethyst')
    b(0,21.71,0,9.44,2.59,8.78,'plum')
    b(0,21.55,0,9.69,1.13,9.04,'scarlet')
    b(.36,23.52,-.21,7.24,2.01,6.81,'plum')
    b(1.11,24.99,-.5,5.08,2.36,4.97,'amethyst',-22.5)
    b(2.56,26.06,-.73,3.47,2.08,3.22,'plum',-22.5)
    b(4.35,26.11,-.66,1.96,1.38,1.92,'amethyst',-22.5)
    b(5.43,25.33,-.74,1.31,1.31,1.31,'gold',45)
    m.jewel(0,21.69,4.7,2.13,'flame')
    for s in (-1,1):
        b(2.14*s,21.68,4.58,.63,.63,.29,'shine',45)
    # Кристалл в золотых лапках на посохе. Пламя всегда держится выше ладони.
    m.hand(1)
    b(.04,-1,1.03,1.27,22.94,1.19,'bark',south='bronze')
    for y in (-11.91,-8.22,3.33,8,9.53):
        b(0,y,1.05,1.73,.83,1.68,'brass')
    b(0,10.14,1.03,3.6,.98,2.14,'gold')
    for s in (-1,1):
        b(1.82*s,11.56,1.05,.99,3.64,1.22,'brass',-22.5*s)
        b(2*s,12.88,1.11,.82,1.13,1.27,'shine')
    b(0,12.46,1.1,2.69,2.69,2.28,'azure',45)
    b(0,12.7,1.47,1.96,1.96,1.93,'ice',45)
    b(0,12.98,2.46,.75,1.24,.39,'frost')
    b(0,14.61,1.04,1.28,1.28,1.24,'ice',45)
    if m.pose == 'cast':
        for s in (-1,1):
            b(s*3.34,13.07,1.19,.74,.74,.81,'ice',45)
        b(0,16.62,1.01,.71,.71,.73,'frost',45)
    m.hand(-1)
    boost = 1.26 if m.pose=='cast' else 1
    for x,y,z,w,h,d,color in [
        (0,3.3,1.45,3.11,2.8,2.72,'ember'),(-.24,4.35,1.45,2.84,2.43,2.61,'flame'),
        (-.61,5.53,1.51,1.57,2.3,1.62,'flame'),(-1.08,6.78,1.57,.82,1.19,.78,'sun'),
        (1.29,4.45,1.29,1.17,2.83,1.63,'flame'),(.06,3.6,2.15,2.06,2.03,1.93,'sun'),
        (-.37,4.69,2.43,1.16,1.78,1.13,'sun'),(.09,3.51,2.94,1.05,1.18,.81,'core'),
        (-2.16,4.75,1.72,.69,.78,.71,'sun'),(1.86,6.81,1.47,.56,.67,.53,'core')]:
        b(x*boost,y*boost,z,w*boost,h*boost,d*boost,color)


def bee(m, x, y, z, k):
    def part(dx,dy,dz,w,h,d,color,angle=0):
        m.box(x+dx*k,y+dy*k,z+dz*k,w*k,h*k,d*k,color,angle)
    part(0,0,0,3.8,2.77,3.74,'honey')
    part(0,.01,-.78,3.94,2.9,1.08,'choc')
    part(0,0,-1.62,3.93,2.85,.49,'choc')
    part(0,0,-2.36,.74,.7,1.32,'ink')
    for s in (-1,1):
        part(1.13*s,-.02,1.89,.71,1.13,.24,'ink')
        part(1.21*s,.31,2.04,.35,.37,.09,'eye')
        part(1.04*s,1.75,1.4,.4,1.17,.38,'choc',-s*22.5)
        part(1.82*s,1.94,-.44,2.83,.56,1.91,'frost',s*22.5)
    part(0,-.52,1.88,.59,.22,.21,'umber')


def bortnik(m):
    b = m.box
    outfit(m,'linen','marigold','hemp','umber','leather')
    # Рюкзак-улей с тремя ярусами, летком и крышкой.
    b(0,5.56,-5.24,10.03,13.43,5.16,'honey')
    b(0,12.37,-5.29,11.01,1.81,5.79,'bark',up='tan')
    b(0,13.68,-5.29,8.52,.88,4.85,'straw')
    for i in range(4):
        b(0,-.48+3.98*i,-5.23,10.34,.83,5.54,'umber')
        if i < 3: b(0,1.26+3.98*i,-5.23,10.11,.5,5.21,'marigold')
    b(0,1.82,-7.95,4.79,1.18,.41,'ink')
    b(0,.95,-8.3,5.9,.51,1.44,'wood')
    for s in (-1,1):
        b(3.24*s,6.83,2.88,1.49,8.64,.77,'leather')
        b(3.24*s,6.13,3.33,1.85,1.52,.43,'brass')
        b(3.24*s,6.13,3.56,.94,.71,.29,'choc')
        b(2.94*s,5.66,-7.95,1.15,12.43,.37,'bark')
    b(0,4.44,2.97,4.39,3.68,.56,'teal')
    b(0,5.74,3.35,4.56,1.06,.61,'pine')
    b(0,4.77,3.71,.59,.58,.21,'gold')
    b(0,10.35,2.77,7.77,2.36,1.92,'teal')
    b(-1.88,9.27,3.61,4.57,1.74,1.09,'jungle',-22.5)
    m.jewel(0,9.05,4.03,1.87,'honey')
    arms(m,'ivory','marigold','straw','umber','linen','wheat')
    face(m,'leaf','choc',True,True)
    # Сетка защищает затылок и виски, оставляя лицо открытым.
    b(0,15.77,-4.13,9.87,6.19,1.53,'mesh')
    for s in (-1,1):
        b(s*4.62,15.86,-.72,1.18,6.07,7.96,'mesh')
        b(s*4.69,15.85,3.22,.84,6.12,1.25,'wheat')
        b(s*4.65,13.07,-.44,1.41,.84,8.69,'umber')
        for z in (-3.82,-1.81,.18,2.18):
            b(5.24*s,15.93,z,.31,5.74,.34,'hemp')
    b(0,19.11,.02,14.01,.84,12.71,'umber')
    b(0,19.76,.02,14.88,.65,13.14,'wheat')
    b(0,20.31,0,12.26,.83,11.07,'straw')
    b(0,21.82,-.31,9.67,2.92,8.83,'wheat')
    b(0,23.41,-.36,7.88,.87,7.38,'cream')
    b(0,21.41,-.31,9.91,1.47,9.14,'choc')
    for s in (-1,1):
        b(2.08*s,21.68,4.48,3.47,3.03,1.39,'bronze')
        b(2.08*s,21.68,5.04,2.65,2.27,.99,'teal')
        b(2.43*s,22.09,5.56,.84,.83,.16,'ice')
    b(0,21.73,4.77,1.36,.75,.73,'brass')
    # Медовая фляга с пробкой.
    m.hand(-1)
    b(-.12,2.51,1.27,3.37,3.5,2.99,'honey',south='marigold')
    for y in (.91,4.01):
        b(-.12,y,1.27,3.64,.59,3.22,'bronze')
    b(-.12,4.44,1.27,2.07,.75,1.82,'wheat')
    b(-.12,5.06,1.27,1.47,.66,1.48,'wood')
    m.jewel(-.12,2.57,2.86,1.4,'wax','umber')
    # Медовая ложка, янтарные капли и отряд пчёл.
    m.hand(1)
    b(0,2,1.14,1.17,14.55,1.27,'wood')
    b(0,-4.73,1.14,1.59,1.04,1.64,'brass')
    b(0,8.95,1.12,2.56,5.54,2.57,'umber')
    for i,width in enumerate((3.49,4.57,4.76,3.78)):
        b(0,6.76+1.51*i,1.12,width,1.1,width,'straw' if i < 2 else 'honey')
    b(-.82,9.02,3.36,.86,3.99,.64,'wax')
    b(1.41,7.77,2.96,.97,4.07,.85,'honey')
    b(1.41,5.78,2.99,1.0,1.08,.88,'wax')
    m.on('body')
    bee(m,-9.41,15.68,1.52,1.11)
    if m.pose == 'cast':
        bee(m,8.64,22.66,-1.92,.94)
        bee(m,-4.28,24.81,4.59,.77)
    elif m.pose == 'strike':
        bee(m,2.44,8.32,14.37,.78)


def silva(m):
    b = m.box
    outfit(m,'pine','brass','choc','leather','tan')
    # Плащ из нескольких полос с короткими боковыми фалдами.
    for i in range(-2,3):
        length = 22 - abs(i)*1.57
        b(i*2.35,11.31-length*.5,-3.69+.17*abs(i),2.42,length,1.52,
          'jungle' if i%2 else 'pine')
        b(i*2.35,11.47-length,-3.76+.17*abs(i),2.43,.74,1.64,'spring')
    for s in (-1,1):
        b(3.43*s,-1.06,.02,2.38,4.35,5.91,'jungle')
        b(3.46*s,-2.79,3.01,2.4,.74,.36,'leaf')
    b(0,-1.45,3.28,4.42,4.6,.68,'leaf')
    b(0,-3.69,3.26,3.07,3.05,.72,'leaf',45)
    m.jewel(0,-1.77,3.66,1.67,'jade')
    # Колчан с цветным оперением над плечом.
    b(-4.28,7.44,-4.97,4.17,13.16,4.16,'leather',22.5)
    b(-6.48,12.76,-4.97,4.5,1.47,4.38,'gold',22.5)
    for i in range(3):
        x,z = -7.52+1.11*i,-5.95+1.07*i
        y = 18.5+1.39*(i%2)
        b(x,15.46,z,.56,7.19,.56,'oat',22.5)
        b(x-1.42,y,z,1.32,3.02,1.28,'scarlet',22.5)
        b(x-1.86,y+1,z,1.55,.65,1.41,'cream',22.5)
    b(.07,6.31,2.85,1.84,10.32,.68,'leather',22.5)
    b(-.61,6.31,3.14,.42,10.07,.35,'tan',22.5)
    b(0,6.51,3.33,2.18,1.76,.39,'gold',22.5)
    b(0,6.51,3.55,1.17,.77,.24,'umber',22.5)
    b(0,10.56,2.97,8.66,2.34,1.44,'leaf')
    b(0,9.79,3.32,7.36,1.54,1.53,'jungle')
    m.jewel(0,9.98,4.09,2.17,'jade')
    arms(m,'jungle','choc','leather','tan','leaf','fair')
    face(m,'leaf','mahogany')
    # Объёмный капюшон с отворотом, прядями и пером сбоку.
    b(0,16.58,-3.58,10.12,9.43,3.69,'jungle')
    b(0,20.43,-.54,10.72,3.04,10.54,'pine')
    b(0,22.17,-1,8.41,1.68,8.13,'leaf')
    b(0,23.14,-2.85,5.92,1.17,4.82,'pine')
    for s in (-1,1):
        b(s*4.68,15.84,-.03,1.91,8.4,8.98,'pine')
        b(s*4.69,15.48,4.34,1.63,7.84,1.66,'leaf')
        b(s*5.26,15.13,5.24,.52,6.61,.39,'spring')
        b(s*3.55,14.64,4.12,.91,5.59,1.14,'russet')
        b(s*3.58,11.99,4.33,1.16,.83,1.28,'brass')
        b(s*2.03,18.16,4.4,3.33,1.68,.78,'russet',-22.5*s)
        b(s*2.34,19.65,4.92,5.76,2.09,1.49,'leaf',22.5*s)
        b(s*2.25,18.91,5.69,5.18,.53,.42,'spring',22.5*s)
    m.jewel(0,19.41,5.97,1.87,'jade')
    b(5.42,21.04,.59,1.38,6.44,2.07,'scarlet',-22.5)
    b(6.7,23.96,.59,1.11,1.94,1.93,'cream',-22.5)
    b(5.36,20.85,1.64,.34,6.52,.23,'gold',-22.5)
    # Дуга с золотыми наконечниками. В позе «Лесной залп» появляется бирюзовое свечение.
    m.hand(1)
    magic = m.pose == 'cast'
    b(.04,1.74,1.14,1.54,9.23,1.51,'wood',south='tan')
    for s in (-1,1):
        for y,z,length,angle,mat in [(4.07,1.32,2.48,0,'brass'),(6.58,.69,4.06,-22.5,'wood'),
                                      (9.49,-1.09,3.3,-45,'leaf'),(10.98,-2.62,1.89,-45,'gold')]:
            b(0,1.67+s*y,z,1.67,length,1.58,mat,s*angle,'x')
        b(0,1.67+11.85*s,-3.54,.9,1.39,1.14,'jade' if magic else 'spring',-45*s,'x')
        m.jewel(0,1.67+4.05*s,2.13,1.28,'jade')
    b(0,1.66,-3.17,.21,23.1,.24,'ice' if magic else 'cream')
    b(.15,1.43,2.18,1.12,1.18,1.21,'jade',45)
    m.hand(-1)
    b(0,1.18,1.54,2.41,.84,.9,'gold')
    if magic:
        for i in range(3):
            b(-1.36+i*1.41,3.51+1.72*(i%2),1.04,1.28,1.28,.97,'jade',45)
            b(-1.36+i*1.41,2.49+1.38*(i%2),1.04,.38,1.83,.5,'lime')
    else:
        b(0,.35,1.27,.64,.65,7.18,'oat')
        b(0,.35,5.37,1.71,1.36,1.97,'silver',45,'y')
        b(0,.35,-1.82,.81,1.84,2.36,'scarlet')


HEROES = (bastion, elma, bortnik, silva)


def main():
    pack = Path(sys.argv[1]) / 'assets/backpackarena'
    texture = atlas()
    for build in HEROES:
        for pose in ('', 'strike', 'cast'):
            actor = Hero(build.__name__, pose)
            build(actor)
            actor.save(pack, texture)


if __name__ == '__main__':
    main()

