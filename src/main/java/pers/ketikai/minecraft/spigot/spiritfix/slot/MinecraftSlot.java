/*
 *    item-score
 *    Copyright (C) 2025  ketikai
 *
 *    This program is free software: you can redistribute it and/or modify
 *    it under the terms of the GNU General Public License as published by
 *    the Free Software Foundation, either version 3 of the License, or
 *    (at your option) any later version.
 *
 *    This program is distributed in the hope that it will be useful,
 *    but WITHOUT ANY WARRANTY; without even the implied warranty of
 *    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *    GNU General Public License for more details.
 *
 *    You should have received a copy of the GNU General Public License
 *    along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package pers.ketikai.minecraft.spigot.spiritfix.slot;

import lombok.NonNull;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import team.idealstate.sugar.validate.Validation;
import team.idealstate.sugar.validate.annotation.NotNull;

public final class MinecraftSlot extends AbstractSlot {

    public static final String NAMESPACE = "minecraft";

    private final int index;

    public MinecraftSlot(@NonNull String namespace, @NonNull String code) {
        super(namespace, Validation.requireInteger(code, "code must be an integer."));
        this.index = Integer.parseInt(code);
    }

    @Override
    public void setItemStack(@NotNull Player player, @NotNull ItemStack itemStack) {
        PlayerInventory inventory = player.getInventory();
        if (index == -1) {
            inventory.setItemInMainHand(itemStack);
        } else {
            inventory.setItem(index, itemStack);
        }
    }

    @NotNull
    @Override
    public ItemStack getItemStack(@NotNull Player player) {
        return index == -1
                ? player.getInventory().getItemInMainHand()
                : player.getInventory().getItem(index);
    }
}
