package dev.backpackarena.core;

import dev.backpackarena.core.combat.*;
import dev.backpackarena.core.combat.engine.BattleForecast;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.run.RunDecisions.Choice;
import dev.backpackarena.core.run.RunState;
import java.util.*;
import org.junit.jupiter.api.Test;
import static dev.backpackarena.core.run.RunState.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class TacticsTest {
    private static RunState run(String id) {
        var content = TestContent.get();
        return new RunState("Игрок", content.hero(id), content, new Random(9));
    }

    private static void advance(RunState run, int rounds) {
        for (int i=0;i<rounds;i++) {
            int played=run.round();
            run.finishRound(WIN);
            run.decisions().afterTrainingRound(played);
        }
    }

    @Test void routeAppliesToOneFightOnly() {
        for (boolean hard : List.of(false,true)) {
            var run = run("elma");
            advance(run,2);
            assertNull(run.decisions().pending());
            advance(run,1);
            assertEquals(Choice.ROUTE,run.decisions().pending());
            run.decisions().choose(Choice.ROUTE,hard);
            assertThrows(IllegalStateException.class, () -> run.decisions().choose(Choice.ROUTE,hard));
            var bot = run("bastion");
            run.decisions().prepareOpponent(bot);
            assertEquals(hard?0:20,FighterSpec.of(run).relicMod("start-armor"));
            assertEquals(hard?25:0,FighterSpec.of(bot).relicMod("start-armor"));
            assertEquals(0,run.decisions().reward(LOSS));
            assertEquals(0,run.decisions().reward(DRAW));
            int before=run.gold();
            advance(run,1);
            assertEquals(run.content().economy().income(5,true,run.streak())+(hard?6:2),run.gold()-before);
            assertEquals(0,FighterSpec.of(run).relicMod("start-armor"));
            assertNull(run.decisions().route());
            assertTrue(run.isRelicRound());
        }
    }

    @Test void onlyElmaCanSpecializeAndOnlyAfterFive() {
        for (boolean ice : List.of(false,true)) {
            var run=run("elma");
            advance(run,3);
            run.decisions().choose(Choice.ROUTE,false);
            advance(run,1);
            assertNull(run.decisions().pending());
            advance(run,1);
            assertEquals(Choice.ELEMENT,run.decisions().pending());
            run.decisions().choose(Choice.ELEMENT,ice);
            advance(run,2);
            assertEquals(ice?1:0,FighterSpec.of(run).relicMod("chill-bonus"));
            assertEquals(ice?0:1,FighterSpec.of(run).relicMod("burn-bonus"));
            assertNull(run("elma").decisions().element());
        }
        var tank=run("bastion");
        advance(tank,3);
        tank.decisions().choose(Choice.ROUTE,false);
        advance(tank,2);
        assertNull(tank.decisions().pending());
    }

    @Test void noChoicesOnFinishedRunOrOutsideTraining() {
        var run=run("elma");
        for (int i=0;i<5;i++) run.finishRound(WIN);
        assertNull(run.decisions().pending());
        while (!run.isFinished()) run.finishRound(LOSS);
        run.decisions().afterTrainingRound(5);
        assertNull(run.decisions().pending());
    }

    @Test void shieldChoicePreservesRouteAndConsumesExactlyOnce() {
        for (boolean reinforced : List.of(false,true)) {
            var run=run("bastion");
            var grid=run.grid();
            List.copyOf(grid.items()).forEach(grid::remove);
            var shield=run.newInstance(run.content().item("shield"));
            var cactus=run.newInstance(run.content().item("cactus"));
            assertEquals(BackpackGrid.Result.OK,grid.place(shield,0,0));
            assertEquals(BackpackGrid.Result.OK,grid.place(cactus,2,0));
            shield.setCraftLocked(true);
            assertTrue(CraftingEngine.findMatches(grid,run.recipes()).isEmpty());
            shield.setCraftLocked(false);
            var match=CraftingEngine.findMatches(grid,run.recipes()).getFirst();
            assertTrue(run.decisions().reserveShield(match));
            advance(run,3);
            assertEquals(Choice.SHIELD,run.decisions().pending());
            run.decisions().choose(Choice.SHIELD,reinforced);
            assertEquals(1,grid.items().size());
            assertEquals(reinforced?"reinforced_shield":"spiked_shield",grid.items().getFirst().item().def().id());
            assertEquals(Choice.ROUTE,run.decisions().pending());
            assertThrows(IllegalStateException.class,()->run.decisions().choose(Choice.SHIELD,false));
        }
    }

    @Test void sameItemSeparateDelayAndNormalIntervals() {
        var run=run("elma");
        var sword=run.content().item("diamond_sword");
        var spec = new FighterSpec("X",run.hero(),List.of(sword,sword),List.of(),
                Map.of(),List.of(),null,List.of(),List.of(0d,3d));
        var forecast=BattleForecast.calculate(spec,run.content().combat());
        for (int i=0;i<2;i++) {
            final int item=i;
            var times=forecast.events().stream().filter(a -> a.index()==item).map(a -> Math.round(a.time()*10)).toList();
            assertEquals(i==0?List.of(20L,40L,60L,80L,100L):List.of(50L,70L,90L),times);
        }
        ItemInstance instance=run.newInstance(sword);
        instance.setDelaySteps(7);
        assertEquals(3,instance.delaySeconds());
        instance.setDelaySteps(-1);
        assertEquals(0,instance.delaySeconds());
    }

    @Test void staminaForecastMatchesBattleAndUpdatesAfterDelay() {
        var run=run("elma");
        var items=Collections.nCopies(6,run.content().item("diamond_sword"));
        var spec=new FighterSpec("x",run.hero(),items,List.of());
        var target=new FighterSpec("y",run.hero(),List.of(),List.of(),Map.of("max-hp",10000d),List.of());
        var preview=BattleForecast.calculate(spec,run.content().combat());
        var misses=preview.events().stream().filter(a->a.missing()>1e-8).toList();
        assertEquals(.7,misses.getFirst().missing(),.00001);
        assertEquals(101,preview.levels().size());
        var real=CombatSimulator.simulate(spec,target,run.content().combat(),731);
        var events=real.events().stream().filter(a->a.type()==CombatEvent.Type.NO_STAMINA&&a.time()<=10).toList();
        assertEquals(events.size(),misses.size());
        for(int i=0;i<events.size();i++) {
            assertEquals(events.get(i).time(),misses.get(i).time());
            assertEquals(events.get(i).itemIndex(),misses.get(i).index());
        }
        var staggered=new FighterSpec("x",run.hero(),items,List.of(),Map.of(),List.of(),null,List.of(),
                List.of(0d,0d,0d,0d,0d,1d));
        assertTrue(BattleForecast.calculate(staggered,run.content().combat()).events().stream()
                .noneMatch(a->a.time()<=3 && a.missing()>1e-8));
    }

    @Test void specializationOnlyChangesItsOwnElementInBattle() {
        for (boolean ice : List.of(false, true)) {
            var run = run("elma");
            advance(run, 3);
            run.decisions().choose(Choice.ROUTE, false);
            advance(run, 2);
            run.decisions().choose(Choice.ELEMENT, ice);
            var target = new FighterSpec("Цель", run.hero(), List.of(), List.of(), Map.of("max-hp", 10000d), List.of());
            var fight = CombatSimulator.simulate(FighterSpec.of(run), target, run.content().combat(), 731);
            var statuses = fight.events().stream().filter(a -> a.side() == 0 && a.type() == CombatEvent.Type.STATUS
                    && a.source().equals(run.hero().ability().name())).toList();
            var fireHit = statuses.stream().filter(a -> a.note().contains(CombatText.BURN)).findFirst().orElseThrow();
            var iceHit = statuses.stream().filter(a -> a.note().contains(CombatText.CHILL)).findFirst().orElseThrow();
            assertEquals(ice ? 0.5 : 1.5, fireHit.amount(), 1e-8);
            assertEquals(ice ? 2 : 1, iceHit.amount(), 1e-8);
        }
    }

    @Test void delayFollowsTheInstanceAfterMovingIt() {
        var run = run("bastion");
        var grid = run.grid();
        List.copyOf(grid.items()).forEach(grid::remove);
        var sword = run.content().item("wooden_sword");
        var first = run.newInstance(sword);
        var second = run.newInstance(sword);
        first.setDelaySteps(3);
        assertEquals(BackpackGrid.Result.OK, grid.place(first, 0, 0));
        assertEquals(BackpackGrid.Result.OK, grid.place(second, 1, 0));
        grid.remove(grid.items().getFirst());
        assertEquals(BackpackGrid.Result.OK, grid.place(first, 2, 0));
        var spec = FighterSpec.of(run);
        for (int i = 0; i < grid.items().size(); i++) {
            assertEquals(grid.items().get(i).item() == first ? 1.5 : 0, spec.delay(i));
        }
    }

    @Test void delayedArmorAndTimersFireInBattle() {
        var run=run("elma");
        var spec=new FighterSpec("x",run.hero(),List.of(run.content().item("shield"),run.content().item("apple")),
                List.of(),Map.of(),List.of(),null,List.of(),List.of(2d,1d));
        var enemy=new FighterSpec("y",run.hero(),List.of(),List.of());
        var real=CombatSimulator.simulate(spec,enemy,run.content().combat(),1);
        assertTrue(real.events().stream().anyMatch(a->a.itemIndex()==0 && a.time()==2 && a.type()==CombatEvent.Type.BUFF));
        var times=BattleForecast.calculate(spec,run.content().combat()).events().stream()
                .filter(a->a.index()==1).map(a->Math.round(a.time()*10)).toList();
        assertEquals(List.of(50L,90L),times);
    }
}
