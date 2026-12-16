package dev.backpackarena.core.meta;

/** Награда сундука, лутбокса или магазина. */
public record Reward(int coins, int cards, int gems) {

    public static final Reward NONE = new Reward(0, 0, 0);

    public Reward plus(Reward o) {
        return new Reward(coins + o.coins, cards + o.cards, gems + o.gems);
    }
}
