package dev.backpackarena.core.combat;

/**
 * Событие боя для журнала, экрана боя и повтора.
 *
 * <p>{@code side} — кто действовал (0/1, -1 — система): чьё оружие ударило, чей щит заблокировал,
 * чьи шипы ранили, чей Ожог жжёт врага, кто полечился. {@code target} — на кого подействовало
 * (-1 — ни на кого). Поэтому журнал стороны — это всё, что сделала она сама.
 *
 * <ul>
 *   <li>HIT / CRIT — удар: {@code amount} урона, {@code absorbed} из него ушло в броню цели,
 *   {@code note} — что ещё сделал удар («+3♨ +2✚»);</li>
 *   <li>MISS, NO_STAMINA — промах, не хватило выносливости;</li>
 *   <li>NO_MANA — эффект по таймеру не сработал: не хватило маны ({@code amount} — цена);</li>
 *   <li>BLOCK — щит {@code side} поглотил {@code amount} урона атаки {@code target};</li>
 *   <li>THORNS — шипы или отражение {@code side} нанесли {@code amount} атакующему;</li>
 *   <li>STATUS — {@code side} наложил на врага статус (Ожог, Яд, Холод, Оглушение): note «+2♨»;</li>
 *   <li>BUFF — {@code side} получил броню, шипы, ускорение, усиление, вампиризм или ману;</li>
 *   <li>DOT — урон не от удара: Ожог и Яд, наложенные {@code side}, или урон предмета по таймеру;</li>
 *   <li>HEAL — {@code side} восстановил {@code amount} здоровья;</li>
 *   <li>FATIGUE — усталость отняла у {@code side} {@code amount} здоровья;</li>
 *   <li>ABILITY — способность героя;</li>
 *   <li>START — итог эффектов начала боя стороны (note: «+55⛨ +3✹ → +3♨»);</li>
 *   <li>STATE — снимок состояния раз в секунду, в журнал не идёт;</li>
 *   <li>END — конец боя.</li>
 * </ul>
 *
 * {@code quiet} — событие уже показано в строке удара (эффекты «при попадании», вампиризм): его
 * учитывают итоги и всплывающие числа, но отдельной строкой в журнал оно не идёт.
 * {@code text} — готовая фраза для чата и полосы действий; {@code s0}/{@code s1} — состояние сторон.
 */
public record CombatEvent(double time, int side, int target, Type type, double amount, double absorbed,
                          String source, String note, String text, boolean quiet, FighterState s0, FighterState s1, int itemIndex) {

    public CombatEvent(double time, int side, int target, Type type, double amount, double absorbed, String source,
                       String note, String text, boolean quiet, FighterState s0, FighterState s1) {
        this(time, side, target, type, amount, absorbed, source, note, text, quiet, s0, s1, -1);
    }

    public enum Type {
        HIT, CRIT, MISS, NO_STAMINA, NO_MANA, BLOCK, THORNS, STATUS, BUFF, DOT, HEAL, FATIGUE, ABILITY, START, STATE,
        END
    }

    /** То же событие с другой пометкой и фразой (удар дописывается после эффектов «при попадании»). */
    public CombatEvent withNote(String newNote, String newText) {
        return new CombatEvent(time, side, target, type, amount, absorbed, source, newNote, newText, quiet, s0, s1, itemIndex);
    }

    public FighterState state(int s) {
        return s == 0 ? s0 : s1;
    }

    public double hp0() {
        return s0.hp();
    }

    public double hp1() {
        return s1.hp();
    }

    public double armor0() {
        return s0.armor();
    }

    public double armor1() {
        return s1.armor();
    }

    /** Урон по противнику: удар, шипы, Ожог/Яд/урон по таймеру. */
    public boolean dealsDamage() {
        return type == Type.HIT || type == Type.CRIT || type == Type.THORNS || type == Type.DOT;
    }
}
