package com.momosoftworks.coldsweat.api.temperature.modifier;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.data.codec.configuration.EntityTempData;
import com.momosoftworks.coldsweat.util.entity.EntityHelper;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

public class EntitiesTempModifier extends TempModifier
{
    @Override
    protected Function<Double, Double> calculate(LivingEntity affectedEnt, Temperature.Trait trait)
    {
        Level level = affectedEnt.level();
        // Search for entities in an 8-block radius
        AABB aabb = AABB.ofSize(affectedEnt.getBoundingBox().getCenter(), 16, 16, 16);
        List<Entity> entities = WorldHelper.getEntities(affectedEnt.level(), aabb, e -> true);
        // Limit tested entities to 10
        if (entities.size() > 10)
        {    entities = entities.subList(0, 10);
        }

        Map<EntityTempData, EntityEffect> effects = new LinkedHashMap<>();

        for (Entity nearbyEnt : entities)
        {
            // Get temperatures associated with this entity
            Collection<EntityTempData> entityTemps = ConfigSettings.ENTITY_TEMPERATURES.get().get(nearbyEnt.getType());
            for (EntityTempData tempData : entityTemps)
            {
                // Test if the entity and player meet the requirements
                if (tempData.test(nearbyEnt, affectedEnt))
                {
                    // Get the temperature of the entity (considering distance)
                    double entityTemp = tempData.getTemperatureEffect(nearbyEnt, affectedEnt);
                    // Dampen the effect by the number of solid blocks between the entities
                    AtomicInteger blocksBetween = new AtomicInteger();
                    WorldHelper.forBlocksInRay(EntityHelper.getCenterOf(affectedEnt),
                                               EntityHelper.getCenterOf(nearbyEnt),
                                               level,
                                               (state, pos) ->
                                               {
                                                   if (state.isSolidRender(level, pos))
                                                   {    blocksBetween.getAndIncrement();
                                                   }
                                               }, 3);
                    entityTemp /= blocksBetween.get() + 1;
                    // Clamp to maxEffect
                    double maxEffect = tempData.getMaxEffect(nearbyEnt, affectedEnt);
                    double currentTemp = effects.containsKey(tempData) ? effects.get(tempData).temperature() : 0;
                    entityTemp = CSMath.clamp(entityTemp, -maxEffect - currentTemp, maxEffect - currentTemp);
                    // Add temp to total
                    effects.put(tempData, new EntityEffect(currentTemp + entityTemp,
                                                           tempData.getMinTemp(nearbyEnt, affectedEnt),
                                                           tempData.getMaxTemp(nearbyEnt, affectedEnt)));
                }
            }
        }
        return temp ->
        {
            for (EntityEffect effect : effects.values())
            {   temp = CSMath.addWithinRange(temp, effect.temperature(), effect.minTemp(), effect.maxTemp());
            }
            return temp;
        };
    }

    private record EntityEffect(double temperature, double minTemp, double maxTemp) {}
}
