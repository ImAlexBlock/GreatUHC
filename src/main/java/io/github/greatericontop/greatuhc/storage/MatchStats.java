package io.github.greatericontop.greatuhc.storage;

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

import java.util.UUID;

/** Per-match accumulator, flushed once when the match ends. */
public class MatchStats {

    public final UUID uuid;
    public String kit = "";
    public int kills;
    public int deaths;
    public int placement;
    public double damageDealt;
    public double damageTaken;
    public double ratingDelta;
    public double ratingBefore;
    public long playTicks;
    public boolean won;

    public MatchStats(UUID uuid) {
        this.uuid = uuid;
    }
}
