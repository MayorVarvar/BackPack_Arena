package dev.backpackarena.client;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import dev.backpackarena.client.CatalogueArt.Rect;
import dev.backpackarena.client.CatalogueEntries.Entry;
import dev.backpackarena.ui.MenuIdentity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import org.lwjgl.glfw.GLFW;

import static dev.backpackarena.client.CatalogueArt.*;

/** Карточки читают текущие серверные слоты. Отрисовка и ввод используют одни и те же прямоугольники. */
public final class MenuCatalogueScreen extends AbstractContainerScreen<ChestMenu> {
    private enum Action { SLOT, SECTION, PAGE, DESCRIPTION, CLOSE }
    private record Target(Rect rect, Action action, int value, String label) {}
    private static final String NAV = "Навигация";
    private static final Gson JSON = new Gson();
    private final MenuIdentity identity;
    private final CatalogueEntries content;
    private final Map<String, List<Entry>> sections = new LinkedHashMap<>();
    private final List<Target> targets = new ArrayList<>();
    private String kind, section = "";
    private Rect frame, body, details;
    private int page, pageCount = 1, selected = -1, detailScroll, detailLimit, keyFocus = -1;
    private boolean enlargedDetail;
    private double lastX = -1, lastY = -1;

    private MenuCatalogueScreen(ContainerScreen original, MenuIdentity identity) {
        super(original.getMenu(), Minecraft.getInstance().player.getInventory(), Component.literal(identity.title()));
        this.identity = identity;
        kind = identity.kind();
        content = new CatalogueEntries(menu);
    }

    public static Screen replace(Screen next) {
        if (!(next instanceof ContainerScreen original) || Minecraft.getInstance().player == null) return next;
        Optional<String> marker = original.getTitle().visit((style, word) -> {
            String data = style.getInsertion();
            return data != null && data.startsWith(MenuIdentity.MARKER)
                    ? Optional.of(data.substring(MenuIdentity.MARKER.length())) : Optional.empty();
        }, Style.EMPTY);
        if (marker.isEmpty()) return next;
        try {
            MenuIdentity id = JSON.fromJson(marker.get(), MenuIdentity.class);
            if (id == null || id.title() == null || id.kind() == null || id.kind().isEmpty()) return next;
            return new MenuCatalogueScreen(original, id);
        } catch (JsonParseException invalid) {
            return next;
        }
    }

    @Override protected void init() {
        super.init();
        layoutFrame();
        keyFocus = -1;
    }

    private void layoutFrame() {
        int w = Math.min(496, width - (width >= 410 ? 32 : 10));
        int h = Math.min(300, height - (height >= 230 ? 22 : 8));
        // Короткое меню оставляет видимой сцену. Длинные списки занимают всю доступную высоту.
        int tabRows = 0, used = 0;
        for (String label : sections.keySet()) {
            if (NAV.equals(label)) continue;
            int tabWidth = font.width(label) + 19;
            if (used == 0 || used + tabWidth > w - 18) { tabRows++; used = 0; }
            used += tabWidth;
        }
        int navCount = sections.getOrDefault(NAV, List.of()).size();
        int navRows = Math.ceilDiv(navCount, Math.max(1, (w - 18) / 64));
        int pane = paneWidth(w);
        int available = w - 18 - (pane == 0 ? 0 : pane + 7);
        int rows = Math.ceilDiv(cards().size(), columns(available));
        int contentHeight = cards().isEmpty() ? 58 : Math.max(118, rows * (showcase() ? 116 : 52));
        if (kind.equals("RecipeMenu") || section.equals("Форма")) contentHeight = Math.max(contentHeight, 156);
        h = Math.min(h, 49 + tabRows * 19 + navRows * 21 + contentHeight);
        frame = new Rect((width-w)/2, (height-h)/2, w, h);
    }

    @Override protected void renderBg(GuiGraphics g, float tick, int mx, int my) {}
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float tick) {}

    private void collect() {
        if (!content.refresh()) return;
        String previous = section;
        kind = identity.kind();
        if ("CollectionsMenu".equals(kind)) {
            if (identity.title().startsWith("Улучшения")) kind = "UpgradeMenu";
            else if (content.at(11) != null && content.at(11).active()) kind = "CollectionsHeroesMenu";
        }
        sections.clear();
        for (Entry card : content.entries()) {
            String key = MenuCatalogue.section(kind, card.slot());
            sections.computeIfAbsent(key, unused -> new ArrayList<>()).add(card);
        }
        String first = MenuCatalogue.preferredSection(kind);
        if (MenuCatalogue.showEmpty(kind, content.slots())) sections.putIfAbsent(first, List.of());
        if (sections.containsKey(previous) && !previous.equals(NAV)) section = previous;
        else section = sections.containsKey(first) ? first : sections.keySet().stream().filter(s -> !s.equals(NAV)).findFirst().orElse("");
        if (!section.equals(previous) || content.at(selected) == null) {
            page = 0;
            chooseFirst();
        }
    }

    private List<Entry> cards() { return sections.getOrDefault(section, List.of()); }
    private void chooseFirst() {
        selected = cards().isEmpty() ? -1 : cards().getFirst().slot();
        detailScroll = 0;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        collect();
        layoutFrame();
        targets.clear();
        boolean moved = mx != lastX || my != lastY;
        lastX = mx;
        lastY = my;
        if (moved) keyFocus = -1;
        scene(g, width, height, MenuCatalogue.scenery(kind));
        if (enlargedDetail) {
            // Отдельный проход исключает попадание трёхмерных иконок карточек поверх описания.
            int dw = Math.min(320, frame.w()-14);
            int dh = Math.min(250, height-18);
            details = new Rect((width-dw)/2, (height-dh)/2, dw, dh);
            description(g, details, true);
            control(g, new Rect(details.right()-24,details.y()+5,18,18),"×",Action.DESCRIPTION,-1,mx,my,false);
            return;
        }
        box(g, frame, EDGE, DEEP);
        int x = frame.x(), y = frame.y(), w = frame.w();
        g.fillGradient(x+1, y+1, frame.right()-1, y+30, 0xFF423729, 0xFF2E2922);
        g.fill(x+9,y+9,x+11,y+21,GOLD);
        g.drawString(font, fit(font, title.getString(), w-52), x+18, y+12, GOLD);
        Rect close = new Rect(frame.right()-25, y+6, 18, 18);
        control(g, close, "×", Action.CLOSE, 0, mx, my, false);

        int top = tabs(g, mx, my, y+32);
        int bottom = navigation(g, mx, my);
        int pane = paneWidth(w);
        body = new Rect(x+9, top+4, w-18-(pane == 0 ? 0 : pane+7), Math.max(30, bottom-top-8));
        details = pane == 0 ? null : new Rect(body.right()+7, body.y(), pane, body.h());
        if (kind.equals("ItemCardMenu") && section.equals("Форма")) shape(g, mx, my);
        else if (kind.equals("RecipeMenu") && section.equals("Рецепты")) recipes(g, mx, my);
        else grid(g, mx, my);
        if (moved && !enlargedDetail && body.has(mx, my)) {
            Target hit = hit(mx, my);
            if (hit != null && (hit.action == Action.SLOT || hit.action == Action.DESCRIPTION)) select(hit.value);
        }
        if (details != null) description(g, details, false);
        if (keyFocus >= 0 && keyFocus < targets.size()) {
            Rect r = targets.get(keyFocus).rect;
            g.renderOutline(r.x(), r.y(), r.w(), r.h(), GOLD);
        }
    }

    private int tabs(GuiGraphics g, int mx, int my, int y) {
        List<String> tabs = sections.keySet().stream().filter(s -> !s.equals(NAV)).toList();
        if (tabs.size() <= 1) return y;
        int left = frame.x()+9, dx = left;
        for (String s : tabs) {
            int w = Math.min(frame.w()-18, font.width(s)+16);
            if (dx+w > frame.right()-8 && dx > left) { dx = left; y += 19; }
            Rect r = new Rect(dx,y,w,17);
            control(g,r,s,Action.SECTION,0,mx,my,s.equals(section));
            dx += w+3;
        }
        return y+18;
    }

    private int navigation(GuiGraphics g, int mx, int my) {
        List<Entry> nav = sections.getOrDefault(NAV, List.of());
        if (nav.isEmpty()) return frame.bottom()-5;
        int available = frame.w()-18;
        int columns = Math.min(nav.size(), Math.max(1,available/64));
        int rows = Math.ceilDiv(nav.size(),columns);
        int y = frame.bottom()-6-21*rows;
        g.fill(frame.x()+7,y-4,frame.right()-7,y-3,0xFF69543C);
        int step = (available+3)/columns;
        for (int i=0; i<nav.size(); i++) {
            Entry e = nav.get(i);
            int col=i%columns, row=i/columns;
            Rect r = new Rect(frame.x()+9+col*step,y+row*21,Math.min(step-3,111),19);
            boolean active = e.lore().stream().anyMatch("Вы здесь"::equals);
            box(g,r,r.has(mx,my)?GOLD:active?0xFF93AA8C:0xFF6D5C47,active?SELECTED:0xFF312B24);
            boolean drawIcon = r.w() >= font.width(e.title())+23;
            if (drawIcon) icon(g,e.icon(),r.x()+3,r.y()+2,15);
            int tx = drawIcon ? r.x()+21 : r.x()+4;
            g.drawString(font,fit(font,e.title(),r.right()-tx-3),tx,r.y()+6,active?MINT:INK);
            targets.add(new Target(r,Action.SLOT,e.slot(),e.title()));
        }
        return y-4;
    }

    private int paneWidth(int w) {
        return w >= 400 && selected >= 0 ? Math.clamp(w * 31 / 100, 124, 175) : 0;
    }

    private boolean showcase() {
        return section.equals("Сундуки") || section.equals("Мои сундуки");
    }

    private int columns(int available) {
        if (showcase()) return Math.max(1, Math.min(cards().size(), available / 82));
        return Math.clamp(available / 136, 1, 3);
    }

    private void grid(GuiGraphics g, int mx, int my) {
        List<Entry> list = cards();
        if (list.isEmpty()) {
            String text = MenuCatalogue.empty(kind);
            if (!text.isBlank()) g.drawWordWrap(font,Component.literal(text),body.x()+12,body.y()+18,body.w()-24,MUTED);
            pageCount=1;
            return;
        }
        boolean showcase = showcase();
        int columns = columns(body.w());
        int gap=4, cw=(body.w()-(columns-1)*gap)/columns;
        int ch=showcase ? Math.min(112,Math.max(50,body.h()-22)) : 48;
        int rows=Math.max(1,(body.h()+gap)/(ch+gap));
        if (list.size()>rows*columns) rows=Math.max(1,(body.h()-19+gap)/(ch+gap));
        int capacity=rows*columns;
        pageCount=Math.ceilDiv(list.size(),capacity);
        page=Math.clamp(page,0,pageCount-1);
        for (int n=0; n<Math.min(capacity,list.size()-page*capacity); n++) {
            Entry e=list.get(n+page*capacity);
            Rect r=new Rect(body.x()+n%columns*(cw+gap),body.y()+n/columns*(ch+gap),cw,ch);
            card(g,r,e,mx,my,showcase);
        }
        pager(g,mx,my);
    }

    private void card(GuiGraphics g, Rect r, Entry e, int mx, int my, boolean showcase) {
        boolean hot = r.has(mx,my), picked = selected == e.slot();
        box(g,r,hot?GOLD:picked?0xFFA08E65:0xFF625342,hot||picked?0xFF423B2E:CARD);
        int size=showcase?Math.min(54,r.h()-33):24;
        int ix=showcase?r.x()+(r.w()-size)/2:r.x()+6;
        int iy=showcase?r.y()+7:r.y()+(r.h()-size)/2;
        if (showcase) g.fillGradient(r.x()+2,r.y()+2,r.right()-2,r.y()+size+10,0xFF5B4932,0xFF393026);
        icon(g,e.icon(),ix,iy,size);
        int tx=showcase?r.x()+6:ix+size+6;
        int tw=r.right()-tx-5;
        int ty=showcase?iy+size+5:r.y()+6;
        List<FormattedCharSequence> label=wrap(font,e.title(),tw);
        int maxLines=Math.min(2,Math.max(1,(r.bottom()-ty-3)/10));
        for (int i=0; i<Math.min(maxLines,label.size()); i++) g.drawString(font,label.get(i),tx,ty+10*i,INK);
        int sy=ty+Math.min(maxLines,label.size())*10+3;
        if (!e.lore().isEmpty() && sy+9<r.bottom()-2) {
            String hint = showcase ? e.lore().stream().filter(line -> line.startsWith("Цена:")).findFirst()
                    .orElse(e.lore().getFirst()).split(" · ", 2)[0] : e.lore().getFirst();
            int hintWidth = details == null && sy + 9 > r.bottom() - 13 ? tw - 13 : tw;
            g.drawString(font, fit(font, hint, hintWidth), tx, sy, showcase ? GOLD : MUTED);
        }
        targets.add(new Target(r,Action.SLOT,e.slot(),e.title()));
        if (details==null && !enlargedDetail) {
            Rect info=new Rect(r.right()-13,r.bottom()-13,12,12);
            box(g,info,0xFF826A48,DEEP);
            g.drawCenteredString(font,"i",info.x()+6,info.y()+2,GOLD);
            targets.add(new Target(info,Action.DESCRIPTION,e.slot(),"Описание"));
        }
    }

    private void shape(GuiGraphics g, int mx, int my) {
        pageCount=1;
        int cell=Math.min(36,Math.min((body.w()-12)/4,(body.h()-12)/3));
        int x=body.x()+(body.w()-cell*4)/2, y=body.y()+6;
        for(int row=0;row<3;row++) for(int col=0;col<4;col++) {
            int slot=19+row*9+col;
            Rect r=new Rect(x+col*cell,y+row*cell,cell-2,cell-2);
            Entry e=content.at(slot);
            box(g,r,e==null?0xFF584D40:GOLD,e==null?DEEP:0xFF554632);
            if(e!=null) {
                icon(g,e.icon(),r.x()+3,r.y()+3,cell-8);
                targets.add(new Target(r,details==null?Action.DESCRIPTION:Action.SLOT,slot,e.title()));
            }
        }
    }

    private void recipes(GuiGraphics g, int mx, int my) {
        List<Integer> starts=new ArrayList<>();
        for(int i=0;i<45;i+=9) if(content.at(i+4)!=null) starts.add(i);
        if (starts.isEmpty()) {
            g.drawWordWrap(font, Component.literal(MenuCatalogue.empty(kind)), body.x()+12, body.y()+12, body.w()-24, MUTED);
        }
        int h=42, cap=Math.max(1,(body.h()+4)/(h+4));
        if(starts.size()>cap) cap=Math.max(1,(body.h()-19)/(h+4));
        pageCount=Math.max(1,Math.ceilDiv(starts.size(),cap));
        page=Math.clamp(page,0,pageCount-1);
        for(int i=0;i<Math.min(cap,starts.size()-page*cap);i++) {
            int start=starts.get(page*cap+i);
            Rect r=new Rect(body.x(),body.y()+i*(h+4),body.w(),h);
            box(g,r,0xFF685842,CARD);
            Entry result=content.at(start+4), formula=content.at(start+3);
            String text=formula!=null&&!formula.lore().isEmpty()?formula.lore().getFirst():result.title();
            g.drawString(font,fit(font,text,r.w()-12),r.x()+6,r.y()+5,INK);
            int dx=r.x()+6;
            for(int j=0;j<5;j++) {
                Entry e=content.at(start+j);
                if(e==null) continue;
                if(j==3) {
                    g.drawString(font,"→",dx+2,r.y()+23,GOLD);
                } else icon(g,e.icon(),dx,r.y()+17,21);
                targets.add(new Target(new Rect(dx,r.y()+16,22,24),details==null?Action.DESCRIPTION:Action.SLOT,e.slot(),e.title()));
                dx+=25;
            }
        }
        pager(g,mx,my);
    }

    private void pager(GuiGraphics g, int mx, int my) {
        if(pageCount<=1) return;
        int y=body.bottom()-16, mid=body.x()+body.w()/2;
        if(page>0) control(g,new Rect(mid-44,y,18,16),"‹",Action.PAGE,-1,mx,my,false);
        if(page+1<pageCount) control(g,new Rect(mid+26,y,18,16),"›",Action.PAGE,1,mx,my,false);
        g.drawCenteredString(font,(page+1)+" / "+pageCount,mid,y+4,MUTED);
    }

    private void control(GuiGraphics g,Rect r,String label,Action action,int value,int mx,int my,boolean active) {
        box(g,r,r.has(mx,my)?GOLD:active?0xFF88A18D:0xFF665744,active?SELECTED:r.has(mx,my)?0xFF504330:CARD);
        g.drawCenteredString(font,fit(font,label,r.w()-4),r.x()+r.w()/2,r.y()+(r.h()-8)/2,active?MINT:INK);
        targets.add(new Target(r,action,value,label));
    }

    private void description(GuiGraphics g,Rect r,boolean modal) {
        box(g,r,EDGE,0xFF2A261E);
        Entry e=content.at(selected);
        if(e==null) return;
        int size=Math.min(42,Math.max(23,r.h()/5)), pad=8;
        int cx=r.x()+r.w()/2;
        int base=r.y()+6;
        icon(g,e.icon(),cx-size/2,base,size);
        int top=base+size+6;
        List<FormattedCharSequence> lines=new ArrayList<>(wrap(font,e.title(),r.w()-2*pad-3));
        int names=lines.size();
        if (e.amount()>1) lines.addAll(wrap(font,"Количество · "+e.amount(),r.w()-2*pad-3));
        for(String line:e.lore()) lines.addAll(wrap(font,line,r.w()-2*pad-3));
        int visible=Math.max(1,(r.bottom()-top-5)/11);
        detailLimit=Math.max(0,lines.size()-visible);
        detailScroll=Math.clamp(detailScroll,0,detailLimit);
        g.enableScissor(r.x()+2,top,r.right()-2,r.bottom()-3);
        for(int i=0;i<Math.min(visible,lines.size()-detailScroll);i++) {
            int idx=i+detailScroll;
            g.drawString(font,lines.get(idx),r.x()+pad,top+i*11,idx<names?GOLD:INK);
        }
        g.disableScissor();
        if(detailLimit>0) {
            int railH=r.bottom()-top-5, thumb=Math.max(6,railH*visible/lines.size());
            int yy=top+(railH-thumb)*detailScroll/detailLimit;
            g.fill(r.right()-4,top,r.right()-3,top+railH,0xFF574C3E);
            g.fill(r.right()-5,yy,r.right()-3,yy+thumb,GOLD);
        }
    }

    private void select(int slot) {
        if (selected!=slot) { selected=slot; detailScroll=0; }
    }

    private Target hit(double mx,double my) {
        for(int i=targets.size()-1;i>=0;i--) if(targets.get(i).rect.has(mx,my)) return targets.get(i);
        return null;
    }

    private void activate(Target hit,int button) {
        switch(hit.action) {
            case CLOSE -> onClose();
            case SECTION -> {section=hit.label;page=0;chooseFirst();keyFocus=-1;}
            case PAGE -> {page=Math.clamp(page+hit.value,0,pageCount-1);keyFocus=-1;}
            case DESCRIPTION -> {enlargedDetail=hit.value>=0;if(enlargedDetail) select(hit.value);keyFocus=-1;}
            case SLOT -> {
                select(hit.value);
                if(minecraft.gameMode!=null && minecraft.player!=null && minecraft.player.containerMenu==menu)
                    minecraft.gameMode.handleInventoryMouseClick(menu.containerId,hit.value,button,hasShiftDown()?ClickType.QUICK_MOVE:ClickType.PICKUP,minecraft.player);
            }
        }
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        Target target=hit(mx,my);
        if(target!=null && (button==0 || button==1 && target.action==Action.SLOT)) activate(target,button);
        return true;
    }

    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        if(dy==0) return false;
        int step=dy>0?-1:1;
        if(details!=null && details.has(mx,my)) detailScroll=Math.clamp(detailScroll+2*step,0,detailLimit);
        else if(!enlargedDetail && body.has(mx,my)) page=Math.clamp(page+step,0,pageCount-1);
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int b) {return true;}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy) {return true;}

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(key==GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(key,scan)) {
            if(enlargedDetail) enlargedDetail=false;
            else onClose();
            return true;
        }
        if(key==GLFW.GLFW_KEY_TAB && !targets.isEmpty()) {
            keyFocus=Math.floorMod(keyFocus+(hasShiftDown()?-1:1),targets.size());
            Target t=targets.get(keyFocus);
            if(t.action==Action.SLOT) select(t.value);
            return true;
        }
        if(key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_SPACE) {
            if(keyFocus>=0 && keyFocus<targets.size()) activate(targets.get(keyFocus),0);
            return true;
        }
        int direction=key==GLFW.GLFW_KEY_PAGE_DOWN?1:key==GLFW.GLFW_KEY_PAGE_UP?-1:0;
        if(direction!=0) {
            if(enlargedDetail) detailScroll=Math.clamp(detailScroll+direction*5,0,detailLimit);
            else page=Math.clamp(page+direction,0,pageCount-1);
        }
        return true;
    }
}



