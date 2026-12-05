package io.github.greatericontop.greatuhc.team;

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

/** Bukkit-free team sizing rules, so the arithmetic can be checked without a server. */
public final class TeamRules {

    private TeamRules() {
    }

    /**
     * Team cap for {@code players} online lobby players.
     *
     * <p>Nobody can team up below {@code minPlayers}, and above that the cap is half the lobby so a team can
     * never be more than half of it. Results for minPlayers=4, cap=3: 1..7 players gives 1,1,1,2,3,3,3.
     */
    public static int maxTeamSize(int players, int minPlayers, int cap) {
        if (cap <= 1 || players < minPlayers) {
            return 1;
        }
        return Math.max(1, Math.min(cap, (players + 1) / 2));
    }
}
