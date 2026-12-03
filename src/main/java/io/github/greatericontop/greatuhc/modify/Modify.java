package io.github.greatericontop.greatuhc.modify;

/*
 * Copyright (C) 2023-present greateric.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty  of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import java.util.EnumSet;
import java.util.Set;

/** Every game modify, with its config id and its selection kind. */
public enum Modify {

    // Applied by :modifies.default_enabled:
    HOT_HANDS("hot_hands", Kind.DEFAULT),
    BETTER_TOOLS("better_tools", Kind.DEFAULT),
    LOOT_CHEST("loot_chest", Kind.DEFAULT),
    NATURAL_TALENT("natural_talent", Kind.DEFAULT),
    DYNAMIC_BALANCE("dynamic_balance", Kind.DEFAULT),
    FOCUS_FIGHT("focus_fight", Kind.DEFAULT),

    // Rolled independently from :modifies.pool:
    HUMID("humid", Kind.RANDOM),
    SHALLOWS("shallows", Kind.RANDOM),
    LUMBERJACK("lumberjack", Kind.RANDOM),
    TRIPLE_ORE("triple_ore", Kind.RANDOM),
    GOLDEN_LEAVES("golden_leaves", Kind.RANDOM),
    NO_FALL_DAMAGE("no_fall_damage", Kind.RANDOM),
    NO_SHIELD("no_shield", Kind.RANDOM),
    ANCIENT_COMBAT("ancient_combat", Kind.RANDOM),
    SILENCE_FIX("silence_fix", Kind.RANDOM),
    CRAZY_ENCHANT("crazy_enchant", Kind.RANDOM),
    NO_BOW("no_bow", Kind.RANDOM),
    UNBREAKABLE("unbreakable", Kind.RANDOM);

    public enum Kind {
        DEFAULT, RANDOM
    }

    private final String id;
    private final Kind kind;

    Modify(String id, Kind kind) {
        this.id = id;
        this.kind = kind;
    }

    public String id() {
        return id;
    }

    public Kind kind() {
        return kind;
    }

    /** Display name key, e.g. {@code modify.hot_hands.name}. */
    public String nameKey() {
        return "modify." + id + ".name";
    }

    /** Lore description key, e.g. {@code modify.hot_hands.description}. */
    public String descriptionKey() {
        return "modify." + id + ".description";
    }

    public static Modify byId(String id) {
        for (Modify modify : values()) {
            if (modify.id.equals(id)) {
                return modify;
            }
        }
        return null;
    }

    public static Set<Modify> none() {
        return EnumSet.noneOf(Modify.class);
    }
}
