/*******************************************************************************
 * Copyright (C) 2020 CraftedMods (see https://github.com/CraftedMods)
 * 
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 ******************************************************************************/
package craftedMods.recipes.addons.gardencloche;

import craftedMods.recipes.base.AbstractRecipe;
import net.minecraft.item.ItemStack;

/**
 * A single garden cloche crop: a seed planted on a soil block, producing a set of
 * drops.
 *
 * @author Omgise (unofficial GTNH-support branch)
 */
public class ClocheRecipe extends AbstractRecipe
{

    public ClocheRecipe (ItemStack seed, ItemStack soil, ItemStack[] drops)
    {
        add (soil, ingredients);
        add (seed, ingredients);
        addAll (drops, results);
    }

}
