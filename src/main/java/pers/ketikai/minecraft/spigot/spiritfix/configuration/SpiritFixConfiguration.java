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

package pers.ketikai.minecraft.spigot.spiritfix.configuration;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import lombok.AccessLevel;
import lombok.Data;
import lombok.NonNull;
import lombok.Setter;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.OfflinePlayer;
import pers.ketikai.minecraft.spigot.spiritfix.exception.SpiritFixException;
import team.idealstate.sugar.next.calculate.Expression;
import team.idealstate.sugar.next.context.Context;
import team.idealstate.sugar.next.context.annotation.component.Configuration;
import team.idealstate.sugar.next.context.annotation.feature.Scope;
import team.idealstate.sugar.string.StringUtils;
import team.idealstate.sugar.validate.Validation;
import team.idealstate.sugar.validate.annotation.NotNull;

@Data
@Configuration(uri = "/config.yml", release = Context.RESOURCE_EMBEDDED + "/config.yml")
@Scope(Scope.PROTOTYPE)
public class SpiritFixConfiguration {

    public interface Holder {
        void setConfiguration(@NotNull SpiritFixConfiguration configuration);
    }

    @NonNull
    @JsonDeserialize(using = VariablesDeserializer.class)
    private final List<Variable> variables;

    @NonNull
    private final List<Fixer> fixers;

    @Data
    public static class Fixer {
        @NonNull
        private final Long id;
        @NonNull
        private final List<Transformer> transformers;
    }

    public enum TransformerType {
        DISPLAY_NAME,
        NEIGE_ID;
    }

    @Data
    public static class Transformer {
        @NonNull
        private final Pattern pattern;
        @NonNull
        private final TransformerType type;
        @NonNull
        @JsonDeserialize(contentAs = Mapping.class)
        private final List<Mapping> mappings;
        @NonNull
        @JsonDeserialize(contentUsing = ExpressionDeserializer.class)
        private final List<Expression> conditions;
        @NonNull
        @JsonDeserialize(contentAs = Transform.class)
        private final List<Transform> transforms;
    }

    @Data
    public static class Mapping {
        @NonNull
        private final String into;
        @NonNull
        private final String from;
    }

    public enum TransformType {
        LORE,
        NEIGE_DATA;
    }

    @Data
    public static class Transform {
        private static final Pattern DEFAULT = Pattern.compile("null");
        @NonNull
        @JsonDeserialize(using = PatternDeserializer.class)
        private final Pattern pattern;
        @NonNull
        private final String replacement;
        @NonNull
        private final TransformType type;
        private final String source;
        private final Integer index;
        private final Datatype datatype;
        @JsonDeserialize(using = ExpressionDeserializer.class)
        private final Expression algorithm;
    }

    @Data
    @SuppressWarnings("unused")
    @JsonDeserialize(using = VariableDeserializer.class)
    public static class Variable {
        private static final Set<Class<?>> NUMBER_CLASSES = Collections.unmodifiableSet(new HashSet<>(
                Arrays.asList(byte.class, short.class, int.class, long.class, float.class, double.class)));

        @NotNull
        public static Map<String, Number> parseExpressionContext(
                @NotNull OfflinePlayer offlinePlayer, @NotNull List<Variable> variables) {
            Validation.notNull(offlinePlayer, "Offline player must not be null.");
            Validation.notNull(variables, "Variables must not be null.");
            Map<String, Number> context = new HashMap<>(variables.size());
            for (Variable variable : variables) {
                context.put(variable.getName(), variable.asBigDecimal(offlinePlayer));
            }
            return context;
        }

        @NonNull
        @Setter(AccessLevel.PRIVATE)
        private String name = "";

        @NonNull
        private final Object value;

        @Setter(AccessLevel.PRIVATE)
        private Number cache = null;

        @NotNull
        public Variable validate() {
            Class<?> valueClass = value.getClass();
            if (NUMBER_CLASSES.contains(valueClass) || value instanceof Number) {
                return this;
            }
            if (!(value instanceof String)) {
                throw new SpiritFixException("Unsupported value type: " + valueClass.getName());
            }
            String text = (String) value;
            if (text.trim().isEmpty()) {
                throw new SpiritFixException("Unsupported value content: " + text);
            }
            return this;
        }

        @NotNull
        private Number doParseAndCache(OfflinePlayer offlinePlayer) {
            validate();
            String text = (String) value;
            Number number = null;
            try {
                number = Integer.parseInt(text);
            } catch (NumberFormatException e) {
                try {
                    number = Double.parseDouble(text);
                } catch (NumberFormatException ignored) {
                }
            }
            if (number != null) {
                this.cache = number;
                return number;
            }
            String placeholders = PlaceholderAPI.setPlaceholders(offlinePlayer, text);
            if (!text.equals(placeholders)) {
                if (StringUtils.isInteger(placeholders)) {
                    try {
                        return Long.parseLong(placeholders);
                    } catch (NumberFormatException e) {
                        return new BigInteger(placeholders);
                    }
                } else if (StringUtils.isDecimal(placeholders)) {
                    try {
                        return Double.parseDouble(placeholders);
                    } catch (NumberFormatException e) {
                        return new BigDecimal(placeholders);
                    }
                }
            }
            throw new SpiritFixException("Unsupported value content: " + text);
        }

        @NotNull
        public Number asNumber(OfflinePlayer offlinePlayer) {
            if (cache == null) {
                return doParseAndCache(offlinePlayer);
            }
            return cache;
        }

        @NotNull
        public BigInteger asBigInteger(OfflinePlayer offlinePlayer) {
            Number number = asNumber(offlinePlayer);
            if (number instanceof BigInteger) {
                return (BigInteger) number;
            }
            return new BigInteger(number.toString());
        }

        @NotNull
        public BigDecimal asBigDecimal(OfflinePlayer offlinePlayer) {
            Number number = asNumber(offlinePlayer);
            if (number instanceof BigDecimal) {
                return (BigDecimal) number;
            }
            return new BigDecimal(number.toString());
        }

        public int asInt(OfflinePlayer offlinePlayer) {
            return asNumber(offlinePlayer).intValue();
        }

        public long asLong(OfflinePlayer offlinePlayer) {
            return asNumber(offlinePlayer).longValue();
        }

        public float asFloat(OfflinePlayer offlinePlayer) {
            return asNumber(offlinePlayer).floatValue();
        }

        public double asDouble(OfflinePlayer offlinePlayer) {
            return asNumber(offlinePlayer).doubleValue();
        }
    }

    public static class PatternDeserializer extends JsonDeserializer<Pattern> {
        @Override
        public Pattern deserialize(JsonParser jsonParser, DeserializationContext deserializationContext)
                throws IOException, JacksonException {
            return Pattern.compile(jsonParser.getValueAsString());
        }
    }

    public static class VariableDeserializer extends JsonDeserializer<Variable> {
        @Override
        public Variable deserialize(JsonParser jsonParser, DeserializationContext deserializationContext)
                throws IOException, JacksonException {
            return new Variable(jsonParser.getValueAsString()).validate();
        }
    }

    public static class VariablesDeserializer extends JsonDeserializer<List<Variable>> {

        @Override
        public List<Variable> deserialize(JsonParser jsonParser, DeserializationContext deserializationContext)
                throws IOException, JacksonException {
            Map<String, Variable> result = jsonParser.readValueAs(new TypeReference<Map<String, Variable>>() {});
            for (Map.Entry<String, Variable> entry : result.entrySet()) {
                entry.getValue().setName(entry.getKey());
            }
            return new ArrayList<>(result.values());
        }
    }

    public static class ExpressionDeserializer extends JsonDeserializer<Expression> {
        @Override
        public Expression deserialize(JsonParser jsonParser, DeserializationContext deserializationContext)
                throws IOException, JacksonException {
            return new Expression(jsonParser.getValueAsString()).compile();
        }
    }

    @Data
    public static class Algorithm {
        @JsonDeserialize(using = ExpressionDeserializer.class)
        private final Expression total;

        @NonNull
        @JsonDeserialize(keyAs = String.class, contentUsing = ExpressionDeserializer.class)
        private final Map<String, Expression> attributes;
    }

    @Data
    public static class AttributeValue {
        private static final Comparator<Number> NUMBER_COMPARATOR = Comparator.comparingDouble(Number::doubleValue);

        private final String attribute;
        private final Number[] values;

        public Optional<Number> minVal() {
            return Arrays.stream(values).min(NUMBER_COMPARATOR);
        }

        public Optional<Number> maxVal() {
            return Arrays.stream(values).max(NUMBER_COMPARATOR);
        }
    }

    public enum Datatype {
        LONG,
        DOUBLE;

        public Number as(Number number) {
            switch (this) {
                case LONG:
                    if (number instanceof Long) {
                        return number;
                    }
                    return number.longValue();
                case DOUBLE:
                    if (number instanceof Double) {
                        return number;
                    }
                    return number.doubleValue();
                default:
                    throw new IllegalArgumentException("Unsupported datatype: " + this);
            }
        }

        public String asString(Number number) {
            Number result = as(number);
            return result instanceof Double ? String.format("%.2f", result) : result.toString();
        }
    }
}
