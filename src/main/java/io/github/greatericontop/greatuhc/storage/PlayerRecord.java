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

/** One row of {@code uhc_stats}, kept in memory so reads stay on the main thread. */
public class PlayerRecord {

    public final java.util.UUID uuid;
    public String name;
    public int games;
    public int wins;
    public int kills;
    public int deaths;
    public double damageDealt;
    public double damageTaken;
    public int goldenHeadsEaten;
    public int ultimatesCrafted;
    public int extraUltimatesCrafted;
    public int mobsKilled;
    public int oresMined;
    public double rating;
    public double ratingRd;
    public double peakRating;
    public long lastRdDecay;
    public long playTicks;

    public PlayerRecord(java.util.UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }
}
