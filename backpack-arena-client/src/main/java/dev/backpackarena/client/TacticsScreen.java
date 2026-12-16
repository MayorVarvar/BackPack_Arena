package dev.backpackarena.client;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import dev.backpackarena.ui.TacticsView;
import dev.backpackarena.ui.TacticsView.Card;
import dev.backpackarena.ui.TacticsView.Row;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import static dev.backpackarena.ui.TacticsView.*;

/** Содержимое одного серверного окна. Кнопки вызывают обычный клик по слоту этого же контейнера. */
public final class TacticsScreen extends AbstractContainerScreen<ChestMenu> {
    private static final Gson JSON = new Gson();
    private static final ResourceLocation WOOD = ResourceLocation.withDefaultNamespace("textures/block/dark_oak_planks.png");
    private static final int CREAM = 0xffffefcf, GOLD = 0xffffd477, SAND = 0xffd5c4aa, MINT = 0xff85edc3;
    private static final int DARK = 0xff171519, LINE = 0xff926441, RED = 0xffff816d, SKY = 0xff8ad9ff;
    private static final int AXIS = 150, SPAN = 244;
    private final TacticsView view;
    private final List<Hit> hits = new ArrayList<>();
    private int x, y, mx, my;
    private String tip;
    private record Hit(int l, int t, int w, int h, int slot) {
        boolean inside(double x, double y) { return x>=l && x<l+w && y>=t && y<t+h; }
    }

    private TacticsScreen(ContainerScreen old, TacticsView view) {
        super(old.getMenu(), Minecraft.getInstance().player.getInventory(), Component.literal(view.title()));
        this.view = view;
    }

    public static Screen replace(Screen next) {
        if (!(next instanceof ContainerScreen chest) || chest.getMenu().getRowCount()!=6 ||
                !net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(
                        dev.backpackarena.client.net.LobbyPackets.Action.TYPE)) return next;
        Optional<String> json = chest.getTitle().visit((style,text) -> {
            String tag = style.getInsertion();
            return tag != null && tag.startsWith(MARKER) ? Optional.of(tag.substring(MARKER.length())) : Optional.empty();
        }, Style.EMPTY);
        if (json.isEmpty()) return next;
        try {
            var v = JSON.fromJson(json.get(), TacticsView.class);
            if (v == null || v.title()==null || v.rows()==null || v.cards()==null || v.levels()==null
                    || v.kind()==null || v.subtitle()==null || v.rows().size()>PAGE_SIZE
                    || (!v.kind().equals("PLAN") && v.cards().size()!=2)) return next;
            return new TacticsScreen(chest, v);
        } catch (JsonParseException ignored) { return next; }
    }

    @Override protected void renderBg(GuiGraphics g, float tick, int mx, int my) {}

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float tick) {
        ArenaClient.renderSurround(this,g);
        g.fill(0,0,width,height,0x7708101a);
        hits.clear();
        tip=null;
        boolean plan=view.kind().equals("PLAN");
        int w=plan?510:426, h=plan?280:232;
        x=(width-w)/2; y=(height-h)/2;
        mx=mouseX-x; my=mouseY-y;
        g.pose().pushPose();
        g.pose().translate(x,y,0);
        g.fill(-3,-3,w+3,h+3,0xff130f0a);
        g.fill(-2,-2,w+2,h+2,0xffc7985a);
        for(int i=0;i<w;i+=32) for(int j=0;j<h;j+=32)
            g.blit(RenderType::guiTextured,WOOD,i,j,0,0,Math.min(w-i,32),Math.min(h-j,32),32,32);
        g.fill(0,0,w,h,0x98221914);
        g.fill(4,4,w-4,38,0xc4151419);
        g.fill(5,38,w-5,39,LINE);
        for(int a:new int[]{1,w-5}) for(int b:new int[]{1,h-5}){
            g.fill(a,b,a+4,b+4,0xff5d3b20); g.fill(a,b,a+3,b+3,0xffe6bc73);
        }
        if(plan) drawPlan(g); else drawChoice(g);
        g.pose().popPose();
        if(tip!=null) g.renderTooltip(font,Component.literal(tip),mouseX,mouseY);
    }

    private void drawChoice(GuiGraphics g) {
        center(g,view.title(),213,9,GOLD);
        center(g,view.subtitle(),213,24,CREAM);
        boolean fire=view.kind().equals("ELEMENT"), route=view.kind().equals("ROUTE");
        for(int i=0;i<2;i++){
            int l=12+i*205, mid=l+98;
            int color=fire?(i==0?0xffffa365:SKY):(i==0?MINT:GOLD);
            int tint=fire?(i==0?0xff542818:0xff183c52):(i==0?0xff19463f:0xff523719);
            Card card=view.cards().get(i);
            Hit hit=new Hit(l,48,197,158,i==0?LEFT:RIGHT);
            hits.add(hit);
            boolean over=hit.inside(mx,my);
            g.fill(l,48,l+197,206,over?CREAM:color);
            g.fill(l+1,49,l+196,205,DARK);
            g.fillGradient(l+2,50,l+195,145,tint,0xff171519);
            center(g,card.detail(),mid,56,color);
            icon(g,card.icon(),mid-31,66,62);
            center(g,card.name(),mid,128,CREAM);
            center(g,card.effect(),mid,145,SAND);
            center(g,card.reward(),mid,159,color);
            g.fill(l+9,176,l+188,198,over?color:tint);
            center(g,"Выбрать",mid,183,over?DARK:CREAM);
        }
        center(g,route?"Только на раунд 4":fire?"С раунда 6 до конца забега":"Результат займёт место ингредиентов",213,215,SAND);
    }

    private void drawPlan(GuiGraphics g) {
        icon(g,"ui_battle",7,4,34);
        label(g,view.title()+"  ·  Раунд "+view.round(),44,9,GOLD);
        label(g,view.subtitle(),44,23,CREAM);
        label(g,"Предмет  /  старт",14,47,SAND);
        center(g,"Задержка",454,47,GOLD);
        for(int t=0;t<=10;t++)center(g,t==10?"10 с":String.valueOf(t),at(t),47,SAND);
        for(int i=0;i<PAGE_SIZE;i++){
            int top=60+i*24;
            g.fill(9,top,501,top+23,i%2==0?0xda1b1819:0xe32a221f);
            for (int k=0;k<=10;k++)g.fill(at(k),top,at(k)+1,top+23,0x385d8c99);
            if(i>=view.rows().size())continue;
            Row row=view.rows().get(i);
            icon(g,row.icon(),10,top-1,25);
            label(g,font.plainSubstrByWidth(row.name(),105),36,top+3,CREAM);
            label(g,row.cell()+"  ·  "+row.first(),36,top+13,SAND);
            if(mx>=10 && mx<145 && my>=top && my<top+23)tip=row.name()+" · старт "+row.first();
            g.fill(AXIS,top+11,AXIS+SPAN,top+12,0xff715d49);
            boolean first=true;
            for(var p:row.events()){
                int pos=at(p.time()), cy=top+11;
                boolean missing=p.missing()>1e-8;
                int col=missing?RED:first?GOLD:SKY;
                int size=first?4:2;
                g.fill(pos-size-1,cy-size-1,pos+size+2,cy+size+2,DARK);
                g.fill(pos-size,cy-size,pos+size+1,cy+size+1,col);
                if(missing){
                    g.fill(pos-1,cy-5,pos+2,cy+2,RED);
                    center(g,"−"+fmt(p.missing()),pos,top+1,RED);
                }
                if(Math.abs(mx-pos)<=6 && my>=top && my<top+23)
                    tip=fmt(p.time())+" с · "+(missing?"Не хватает "+fmt(p.missing())+" выносливости":row.name());
                first=false;
            }
            button(g,411,top+2,20,19,"−",i*9+5,0xff523329,row.steps()>0);
            center(g,fmt(row.steps()*.5)+" с",454,top+8,row.steps()>0?GOLD:CREAM);
            button(g,478,top+2,20,19,"+",i*9+7,0xff285346,row.steps()<6);
        }
        if(view.rows().isEmpty())center(g,"Положите предметы в рюкзак",255,115,SAND);
        g.fill(9,183,501,225,0xee101c23);
        label(g,"Выносливость",15,189,MINT);
        label(g,"Запас  "+fmt(view.capacity()),15,203,CREAM);
        label(g,"Прогноз на 10 с",15,214,SAND);
        var levels=view.levels();
        for(int i=0;i<levels.size();i++){
            int a=AXIS+SPAN*i/Math.max(1,levels.size()-1);
            int b=AXIS+SPAN*(i+1)/Math.max(1,levels.size()-1);
            int v=220-(int)Math.round(32*levels.get(i)/Math.max(1,view.capacity()));
            g.fill(a,v,b+1,221,0xff1a554e);
            g.fill(a,v,b+1,v+2,MINT);
            if(mx>=a&&mx<b&&my>=183&&my<225)tip=fmt(i*10.0/(levels.size()-1))+" с  ·  "+fmt(levels.get(i))+" выносливости";
        }
        for(int i=0;i<=10;i++)g.fill(at(i),187,at(i)+1,221,0x4085edc3);
        if(view.failures()==0){
            center(g,"Хватает на",454,194,MINT);center(g,"все атаки",454,206,MINT);
        } else {
            center(g,"Пропусков: "+view.failures(),454,190,RED);
            center(g,fmt(view.firstFail())+" с",454,201,CREAM);
            center(g,"Дефицит "+fmt(view.firstMissing()),454,212,RED);
        }
        label(g,"■ Старт",12,232,GOLD);label(g,"■ Повтор",63,232,SKY);label(g,"■ Дефицит",119,232,RED);
        label(g,"Без влияния врага  ·  Шаг 0,5 с  ·  До 3 с",255,232,SAND);
        button(g,10,249,84,21,"К рюкзаку",BACK,0xff433126,true);
        button(g,100,249,81,21,"Сбросить",RESET,0xff433126,true);
        if(view.pages()>1){
            button(g,201,249,23,21,"<",PREVIOUS,0xff433126,view.page()>0);
            center(g,(view.page()+1)+" / "+view.pages(),250,256,CREAM);
            button(g,278,249,23,21,">",NEXT,0xff433126,view.page()+1<view.pages());
        }
        button(g,389,249,111,21,"Начать бой",START,0xff255639,true);
    }

    private void button(GuiGraphics g,int l,int t,int w,int h,String text,int slot,int color,boolean enabled) {
        Hit hit=new Hit(l,t,w,h,slot);
        if(enabled)hits.add(hit);
        boolean over=enabled&&hit.inside(mx,my);
        g.fill(l,t,l+w,t+h,over?GOLD:enabled?LINE:0xff514639);
        g.fill(l+1,t+1,l+w-1,t+h-1,enabled?color:DARK);
        if(over)g.fill(l+1,t+1,l+w-1,t+h-1,0x20ffffff);
        center(g,text,l+w/2,t+(h-8)/2,enabled?CREAM:0xff796b5e);
    }
    private static int at(double t) { return AXIS+(int)Math.round(t*SPAN/10); }
    private static String fmt(double v) {
        return String.format(Locale.ROOT,"%.2f",v).replaceAll("0+$","").replaceAll("[.]$","").replace('.',',');
    }
    private void center(GuiGraphics g,String text,int mid,int top,int color){g.drawCenteredString(font,text,mid,top,color);}
    private void label(GuiGraphics g,String text,int l,int t,int color){g.drawString(font,text,l,t,color);}
    private static void icon(GuiGraphics g,String id,int l,int t,int size){
        ResourceLocation texture=ResourceLocation.tryParse("backpackarena:textures/item/"+id+".png");
        if(texture!=null)BattlePanel.drawIcon(g,texture,l,t,size);
    }
    @Override public boolean mouseClicked(double mouseX,double mouseY,int button){
        if(button==0 && minecraft.gameMode!=null)for(var hit:hits){
            if(!hit.inside(mouseX-x,mouseY-y))continue;
            minecraft.gameMode.handleInventoryMouseClick(menu.containerId,hit.slot(),0,ClickType.PICKUP,minecraft.player);
            break;
        }
        return true;
    }
    @Override public boolean mouseReleased(double mx,double my,int button){return true;}
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy){return true;}
}
