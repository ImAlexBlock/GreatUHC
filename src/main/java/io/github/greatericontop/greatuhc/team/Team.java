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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** An ordered member list; the first member leads. */
public final class Team {

    public final List<UUID> members = new ArrayList<>();

    public UUID leader() {
        return members.isEmpty() ? null : members.get(0);
    }

    public boolean contains(UUID uuid) {
        return members.contains(uuid);
    }

    public int size() {
        return members.size();
    }
}
