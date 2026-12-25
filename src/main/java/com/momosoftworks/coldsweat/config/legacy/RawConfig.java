package com.momosoftworks.coldsweat.config.legacy;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.momosoftworks.coldsweat.ColdSweat;

import javax.annotation.Nullable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * A TOML file that is edited directly, without a config spec.<br>
 * Used before configs are registered, before NeoForge's config system reads it.
 */
public class RawConfig implements AutoCloseable
{
    private final Path path;
    private final CommentedFileConfig config;
    private boolean changed = false;

    private RawConfig(Path path)
    {
        this.path = path;
        this.config = CommentedFileConfig.builder(path).sync().preserveInsertionOrder().build();
        this.config.load();
    }

    /**
     * @return The config at this path, or null if it doesn't exist or can't be read
     */
    @Nullable
    public static RawConfig open(Path path)
    {
        if (!Files.exists(path)) return null;
        try
        {   return new RawConfig(path);
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Failed to read config file {}", path, e);
            return null;
        }
    }

    @Nullable
    public <T> T get(List<String> setting)
    {   return this.config.get(setting);
    }

    /**
     * Renames a setting, or moves it to another section. Does nothing if the new setting already exists
     */
    public void move(List<String> from, List<String> to)
    {
        Object value = this.config.get(from);
        if (value == null || this.config.contains(to)) return;
        this.config.removeComment(from);
        this.config.remove(from);
        this.config.set(to, value);
        this.changed = true;
    }

    /**
     * Changes the value of a setting, if it exists
     * @param converter Returns the new value. Should return values that are already up-to-date as they are
     */
    public void convert(List<String> setting, UnaryOperator<Object> converter)
    {
        Object value = this.config.get(setting);
        if (value == null) return;
        Object newValue = converter.apply(value);
        if (newValue.equals(value)) return;
        this.config.set(setting, newValue);
        this.changed = true;
        ColdSweat.LOGGER.info("Converted config setting {} from {} to {}", String.join(".", setting), value, newValue);
    }

    /**
     * Applies the converter to every setting in the file
     */
    public void convertAll(UnaryOperator<Object> converter)
    {   this.convertAll(this.config, new ArrayList<>(), converter);
    }

    private void convertAll(UnmodifiableConfig section, List<String> path, UnaryOperator<Object> converter)
    {
        for (Map.Entry<String, Object> entry : new ArrayList<>(section.valueMap().entrySet()))
        {
            List<String> setting = new ArrayList<>(path);
            setting.add(entry.getKey());
            if (entry.getValue() instanceof UnmodifiableConfig)
            {   this.convertAll((UnmodifiableConfig) entry.getValue(), setting, converter);
            }
            else this.convert(setting, converter);
        }
    }

    /**
     * Writes any changes to the file, and keeps a copy of the original
     */
    public void save()
    {
        if (!this.changed) return;
        try
        {   Files.copy(this.path, this.path.resolveSibling(this.path.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
            this.config.save();
            this.changed = false;
        }
        catch (Exception e)
        {   ColdSweat.LOGGER.error("Failed to save config file {}", this.path, e);
        }
    }

    @Override
    public void close()
    {   this.config.close();
    }
}
