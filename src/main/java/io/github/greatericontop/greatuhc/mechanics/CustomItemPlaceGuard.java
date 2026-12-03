package io.github.greatericontop.greatuhc.mechanics;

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

import io.github.greatericontop.greatuhc.GreatUHCMain;
import io.github.greatericontop.greatuhc.customitems.ItemIdUtil;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.Material;
import org.bukkit.event.block.BlockPlaceEvent;

/**
 * Custom items are hand items, not blocks: the dice of god is an end portal frame and would otherwise
 * be placed on the ground and lost.
 */
public class CustomItemPlaceGuard implements Listener {

    private final GreatUHCMain plugin;

    public CustomItemPlaceGuard(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    @EventHandler()
    public void onPlace(BlockPlaceEvent event) {
        // Heads are eaten, never placed: CustomHealingListener cancels that click itself, so leave it alone.
        if (event.getItemInHand().getType() == Material.PLAYER_HEAD) {
            return;
        }
        if (!ItemIdUtil.isCustomItem(event.getItemInHand())) {
            return;
        }
        event.setCancelled(true);
        event.getPlayer().sendMessage(plugin.i18n.tr("item.cannot_place"));
    }
}
