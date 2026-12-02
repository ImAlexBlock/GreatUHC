package io.github.greatericontop.greatuhc.util;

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

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/*
 * Fired by TrueDamageHelper for item abilities that deal true damage.
 * Ported from WeaponMaster's api.TrueDamageEvent so this plugin does not depend on it.
 *
 * Causes: "uhc:ares", "uhc:excalibur", "uhc:scythe".
 * GreatUHC's own true damage (border, chest of fate, ...) does not fire this event
 * and therefore ignores rating handicaps, same as before.
 */
public class TrueDamageEvent extends Event implements Cancellable {

    private static final HandlerList HANDLER_LIST = new HandlerList();
    public static HandlerList getHandlerList() {
        return HANDLER_LIST;
    }
    @Override
    public HandlerList getHandlers() {
        return HANDLER_LIST;
    }

    private boolean cancelled;
    @Override
    public boolean isCancelled() {
        return cancelled;
    }
    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    private LivingEntity target;
    private double amount;
    private final String cause;

    public TrueDamageEvent(LivingEntity target, double amount, String cause) {
        this.target = target;
        this.amount = amount;
        this.cause = cause;
        this.cancelled = false;
    }

    public LivingEntity getTarget() {
        return target;
    }
    public void setTarget(LivingEntity target) {
        this.target = target;
    }
    public double getAmount() {
        return amount;
    }
    public void setAmount(double amount) {
        this.amount = amount;
    }
    public String getCause() {
        return cause;
    }

}
