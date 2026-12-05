package com.auralis.audio.data.local.db

import com.auralis.audio.domain.model.ArtVisSwitchStyle
import com.auralis.audio.domain.model.ComponentAlignment
import com.auralis.audio.domain.model.ComponentSizePreset
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.HeroPresentationMode
import com.auralis.audio.domain.model.HeroSizePreset
import com.auralis.audio.domain.model.NavTabId
import com.auralis.audio.domain.model.PlayerHeroConfig
import com.auralis.audio.domain.model.PreampPlacement
import com.auralis.audio.domain.model.ScreenComponentSlot
import com.auralis.audio.domain.model.ScreenLayoutConfig
import com.auralis.audio.domain.model.UiAnimationConfig
import com.auralis.audio.domain.model.UiBackgroundConfig
import com.auralis.audio.domain.model.UiBackgroundMode
import com.auralis.audio.domain.model.UiButtonStyle
import com.auralis.audio.domain.model.UiColorsConfig
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiComponentStyleConfig
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiEqSliderStyle
import com.auralis.audio.domain.model.UiFontFamilyOption
import com.auralis.audio.domain.model.UiFontWeightPreset
import com.auralis.audio.domain.model.UiIconStyle
import com.auralis.audio.domain.model.UiKnobStyle
import com.auralis.audio.domain.model.UiNavBarPosition
import com.auralis.audio.domain.model.UiNavBarStyle
import com.auralis.audio.domain.model.UiNavigationConfig
import com.auralis.audio.domain.model.UiProfile
import com.auralis.audio.domain.model.UiTransitionCurve
import com.auralis.audio.domain.model.UiTypographyConfig

/**
 * Pure-Kotlin versioned JSON encoder/decoder for [UiConfig] and [UiProfile].
 * Intentionally avoids `org.json` Android framework classes so JVM unit tests execute directly
 * without Android runtime stubs.
 */
object UiProfileJsonCodec {

    const val SCHEMA_ID = "auralis.ui_profile.v1"
    private const val MAX_JSON_BYTES = 512 * 1024
    private const val MAX_NESTING_DEPTH = 16

    fun exportProfileJson(profile: UiProfile): String = buildString {
        val safeConfig = profile.config.sanitized()
        append("{\n")
        append("  \"schema\": ").append(jsonString(SCHEMA_ID)).append(",\n")
        append("  \"schemaVersion\": ").append(UiConfig.CURRENT_SCHEMA_VERSION).append(",\n")
        append("  \"name\": ").append(jsonString(profile.name)).append(",\n")
        append("  \"updatedAtEpochMs\": ").append(profile.updatedAtEpochMs).append(",\n")
        append("  \"config\": ")
        appendConfigJson(safeConfig, indent = "  ")
        append("\n}")
    }

    fun serializeConfigJson(config: UiConfig): String = buildString {
        appendConfigJson(config.sanitized(), indent = "")
    }

    fun parseProfileJson(rawJson: String, assignedId: String): Result<UiProfile> {
        if (rawJson.isBlank()) {
            return Result.failure(IllegalArgumentException("Profile JSON is empty."))
        }
        if (rawJson.length > MAX_JSON_BYTES) {
            return Result.failure(IllegalArgumentException("Profile JSON exceeds maximum 512 KB size."))
        }
        val parsed = runCatching { JsonReader(rawJson).parseValue() }
            .getOrElse { err ->
                return Result.failure(IllegalArgumentException("Malformed JSON: ${err.message}"))
            }
        val root = parsed as? Map<*, *>
            ?: return Result.failure(IllegalArgumentException("Root JSON must be an object."))

        val schema = root["schema"] as? String
        if (schema != SCHEMA_ID) {
            return Result.failure(IllegalArgumentException("Unsupported UI profile schema: '${schema ?: "missing"}'."))
        }
        val schemaVersion = (root["schemaVersion"] as? Number)?.toInt()
        if (schemaVersion == null || schemaVersion < 1 || schemaVersion > UiConfig.CURRENT_SCHEMA_VERSION) {
            return Result.failure(IllegalArgumentException("Unsupported schemaVersion: $schemaVersion."))
        }
        val rawName = (root["name"] as? String)?.trim()?.take(60)
        val safeName = if (rawName.isNullOrEmpty()) "Imported UI Profile" else rawName
        val configObj = root["config"] as? Map<*, *>
            ?: return Result.failure(IllegalArgumentException("Missing 'config' object in profile JSON."))

        val config = decodeConfigMap(configObj)
            ?: return Result.failure(IllegalArgumentException("Invalid or corrupted UI configuration fields."))

        return Result.success(
            UiProfile(
                id = assignedId,
                name = safeName,
                isBuiltIn = false,
                updatedAtEpochMs = System.currentTimeMillis(),
                config = config.sanitized()
            )
        )
    }

    fun deserializeConfigJson(rawJson: String): UiConfig? {
        if (rawJson.isBlank() || rawJson.length > MAX_JSON_BYTES) return null
        val parsed = runCatching { JsonReader(rawJson).parseValue() }.getOrNull() as? Map<*, *> ?: return null
        return decodeConfigMap(parsed)?.sanitized()
    }

    private fun decodeConfigMap(map: Map<*, *>): UiConfig? {
        val designSystem = UiDesignSystem.fromIdOrName(map["designSystem"] as? String)
        val colorsMap = map["colors"] as? Map<*, *>
        val typographyMap = map["typography"] as? Map<*, *>
        val styleMap = map["componentStyle"] as? Map<*, *>
        val bgMap = map["background"] as? Map<*, *>
        val animMap = map["animation"] as? Map<*, *>
        val navMap = map["navigation"] as? Map<*, *>
        val heroMap = map["playerHero"] as? Map<*, *>
        val layoutsMap = map["screenLayouts"] as? Map<*, *>

        val colors = if (colorsMap != null) {
            UiColorsConfig(
                customColorsEnabled = colorsMap.bool("customColorsEnabled", false),
                accentArgb = colorsMap.hexOrLong("accentArgb", 0xFF2BFF7CL),
                secondaryAccentArgb = colorsMap.hexOrLong("secondaryAccentArgb", 0xFF56CCF2L),
                backgroundArgb = colorsMap.hexOrLong("backgroundArgb", 0xFF050608L),
                surfaceArgb = colorsMap.hexOrLong("surfaceArgb", 0xFF0D1015L),
                surfaceVariantArgb = colorsMap.hexOrLong("surfaceVariantArgb", 0xFF151922L),
                primaryTextArgb = colorsMap.hexOrLong("primaryTextArgb", 0xFFE9EFF7L),
                secondaryTextArgb = colorsMap.hexOrLong("secondaryTextArgb", 0xFF8E9BAEL),
                buttonContainerArgb = colorsMap.hexOrLong("buttonContainerArgb", 0xFF2BFF7CL),
                buttonContentArgb = colorsMap.hexOrLong("buttonContentArgb", 0xFF04140BL),
                activeStateArgb = colorsMap.hexOrLong("activeStateArgb", 0xFF2BFF7CL),
                inactiveStateArgb = colorsMap.hexOrLong("inactiveStateArgb", 0xFF6B778AL),
                borderArgb = colorsMap.hexOrLong("borderArgb", 0xFF222936L),
                gradientStartArgb = colorsMap.hexOrLong("gradientStartArgb", 0xFF0A1420L),
                gradientEndArgb = colorsMap.hexOrLong("gradientEndArgb", 0xFF050608L),
                surfaceAlpha = colorsMap.float("surfaceAlpha", 0.94f),
                blurIntensityDp = colorsMap.float("blurIntensityDp", 16f)
            )
        } else UiColorsConfig()

        val typography = if (typographyMap != null) {
            UiTypographyConfig(
                fontFamily = UiFontFamilyOption.fromName(typographyMap.str("fontFamily")),
                fontScale = typographyMap.float("fontScale", 1.0f),
                weightPreset = UiFontWeightPreset.fromName(typographyMap.str("weightPreset")),
                letterSpacingEm = typographyMap.float("letterSpacingEm", 0.0f),
                tabularNumerals = typographyMap.bool("tabularNumerals", true)
            )
        } else UiTypographyConfig()

        val componentStyle = if (styleMap != null) {
            UiComponentStyleConfig(
                cornerRadiusDp = styleMap.float("cornerRadiusDp", 14f),
                borderWidthDp = styleMap.float("borderWidthDp", 1.0f),
                shadowElevationDp = styleMap.float("shadowElevationDp", 4f),
                cardPaddingDp = styleMap.float("cardPaddingDp", 12f),
                sectionSpacingDp = styleMap.float("sectionSpacingDp", 12f),
                buttonStyle = UiButtonStyle.fromName(styleMap.str("buttonStyle")),
                iconStyle = UiIconStyle.fromName(styleMap.str("iconStyle")),
                knobStyle = UiKnobStyle.fromName(styleMap.str("knobStyle")),
                eqSliderStyle = UiEqSliderStyle.fromName(styleMap.str("eqSliderStyle")),
                preampPlacement = PreampPlacement.fromName(styleMap.str("preampPlacement")),
                showNumericEqValues = styleMap.bool("showNumericEqValues", true),
                compactDensity = styleMap.bool("compactDensity", false)
            )
        } else UiComponentStyleConfig()

        val background = if (bgMap != null) {
            UiBackgroundConfig(
                mode = UiBackgroundMode.fromName(bgMap.str("mode")),
                customImageUri = bgMap.str("customImageUri"),
                audioReactiveTint = bgMap.bool("audioReactiveTint", true),
                backdropAlpha = bgMap.float("backdropAlpha", 0.24f),
                backdropBlurDp = bgMap.float("backdropBlurDp", 36f)
            )
        } else UiBackgroundConfig()

        val animation = if (animMap != null) {
            UiAnimationConfig(
                enabled = animMap.bool("enabled", true),
                speedMultiplier = animMap.float("speedMultiplier", 1.0f),
                respectReducedMotion = animMap.bool("respectReducedMotion", true),
                transitionCurve = UiTransitionCurve.fromName(animMap.str("transitionCurve")),
                audioReactiveGlow = animMap.bool("audioReactiveGlow", true)
            )
        } else UiAnimationConfig()

        val navigation = if (navMap != null) {
            val tabOrder = (navMap["bottomTabOrder"] as? List<*>)
                ?.mapNotNull { NavTabId.fromName(it as? String) }
                .orEmpty()
            val hiddenTabs = if (navMap.containsKey("hiddenBottomTabs")) {
                (navMap["hiddenBottomTabs"] as? List<*>)
                    ?.mapNotNull { NavTabId.fromName(it as? String) }
                    ?.toSet()
                    .orEmpty()
            } else {
                setOf(NavTabId.EQUALIZER, NavTabId.VISUALS, NavTabId.STUDIO)
            }
            val labelsMap = (navMap["customTabLabels"] as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) ->
                    val tab = NavTabId.fromName(k as? String)
                    val label = v as? String
                    if (tab != null && label != null) tab to label else null
                }
                ?.toMap()
                .orEmpty()
            val drawerOrder = (navMap["drawerDestinationOrder"] as? List<*>)
                ?.mapNotNull { it as? String }
                .orEmpty()
            val hiddenDrawer = (navMap["hiddenDrawerRoutes"] as? List<*>)
                ?.mapNotNull { it as? String }
                ?.toSet()
                .orEmpty()

            UiNavigationConfig(
                bottomTabOrder = tabOrder,
                hiddenBottomTabs = hiddenTabs,
                showNavLabels = navMap.bool("showNavLabels", true),
                navBarStyle = UiNavBarStyle.fromName(navMap.str("navBarStyle")),
                navBarPosition = UiNavBarPosition.fromName(navMap.str("navBarPosition")),
                customTabLabels = labelsMap,
                drawerDestinationOrder = drawerOrder,
                hiddenDrawerRoutes = hiddenDrawer
            )
        } else UiNavigationConfig()

        val playerHero = if (heroMap != null) {
            PlayerHeroConfig(
                presentationMode = HeroPresentationMode.fromName(heroMap.str("presentationMode")),
                sizePreset = HeroSizePreset.fromName(heroMap.str("sizePreset")),
                cornerRadiusDp = heroMap.float("cornerRadiusDp", 18f),
                showOverlayHint = heroMap.bool("showOverlayHint", true),
                expandOnTap = heroMap.bool("expandOnTap", true),
                showBorder = heroMap.bool("showBorder", true),
                artVisSwitchStyle = ArtVisSwitchStyle.fromName(heroMap.str("artVisSwitchStyle"))
            )
        } else PlayerHeroConfig()

        val decodedLayouts = LinkedHashMap<CustomizableScreenId, ScreenLayoutConfig>()
        layoutsMap?.forEach { (k, v) ->
            val screenId = CustomizableScreenId.fromName(k as? String) ?: return@forEach
            val rawSlots = v as? List<*> ?: return@forEach
            val slots = rawSlots.mapNotNull { item ->
                val slotMap = item as? Map<*, *> ?: return@mapNotNull null
                val compId = UiComponentId.fromName(slotMap.str("componentId")) ?: return@mapNotNull null
                if (compId.screen != screenId) return@mapNotNull null
                ScreenComponentSlot(
                    componentId = compId,
                    visible = slotMap.bool("visible", true),
                    sizePreset = ComponentSizePreset.fromName(slotMap.str("sizePreset")),
                    alignment = ComponentAlignment.fromName(slotMap.str("alignment")),
                    spacingAfterDp = slotMap.int("spacingAfterDp", 12)
                )
            }
            if (slots.isNotEmpty()) {
                decodedLayouts[screenId] = ScreenLayoutConfig(screen = screenId, slots = slots)
            }
        }

        return UiConfig(
            schemaVersion = UiConfig.CURRENT_SCHEMA_VERSION,
            designSystem = designSystem,
            colors = colors,
            typography = typography,
            componentStyle = componentStyle,
            background = background,
            animation = animation,
            navigation = navigation,
            playerHero = playerHero,
            screenLayouts = decodedLayouts
        )
    }

    private fun StringBuilder.appendConfigJson(cfg: UiConfig, indent: String) {
        val i1 = "$indent  "
        val i2 = "$indent    "
        append("{\n")
        append(i1).append("\"schemaVersion\": ").append(cfg.schemaVersion).append(",\n")
        append(i1).append("\"designSystem\": ").append(jsonString(cfg.designSystem.name)).append(",\n")

        // colors
        append(i1).append("\"colors\": {\n")
        append(i2).append("\"customColorsEnabled\": ").append(cfg.colors.customColorsEnabled).append(",\n")
        append(i2).append("\"accentArgb\": ").append(cfg.colors.accentArgb).append(",\n")
        append(i2).append("\"secondaryAccentArgb\": ").append(cfg.colors.secondaryAccentArgb).append(",\n")
        append(i2).append("\"backgroundArgb\": ").append(cfg.colors.backgroundArgb).append(",\n")
        append(i2).append("\"surfaceArgb\": ").append(cfg.colors.surfaceArgb).append(",\n")
        append(i2).append("\"surfaceVariantArgb\": ").append(cfg.colors.surfaceVariantArgb).append(",\n")
        append(i2).append("\"primaryTextArgb\": ").append(cfg.colors.primaryTextArgb).append(",\n")
        append(i2).append("\"secondaryTextArgb\": ").append(cfg.colors.secondaryTextArgb).append(",\n")
        append(i2).append("\"buttonContainerArgb\": ").append(cfg.colors.buttonContainerArgb).append(",\n")
        append(i2).append("\"buttonContentArgb\": ").append(cfg.colors.buttonContentArgb).append(",\n")
        append(i2).append("\"activeStateArgb\": ").append(cfg.colors.activeStateArgb).append(",\n")
        append(i2).append("\"inactiveStateArgb\": ").append(cfg.colors.inactiveStateArgb).append(",\n")
        append(i2).append("\"borderArgb\": ").append(cfg.colors.borderArgb).append(",\n")
        append(i2).append("\"gradientStartArgb\": ").append(cfg.colors.gradientStartArgb).append(",\n")
        append(i2).append("\"gradientEndArgb\": ").append(cfg.colors.gradientEndArgb).append(",\n")
        append(i2).append("\"surfaceAlpha\": ").append(cfg.colors.surfaceAlpha).append(",\n")
        append(i2).append("\"blurIntensityDp\": ").append(cfg.colors.blurIntensityDp).append("\n")
        append(i1).append("},\n")

        // typography
        append(i1).append("\"typography\": {\n")
        append(i2).append("\"fontFamily\": ").append(jsonString(cfg.typography.fontFamily.name)).append(",\n")
        append(i2).append("\"fontScale\": ").append(cfg.typography.fontScale).append(",\n")
        append(i2).append("\"weightPreset\": ").append(jsonString(cfg.typography.weightPreset.name)).append(",\n")
        append(i2).append("\"letterSpacingEm\": ").append(cfg.typography.letterSpacingEm).append(",\n")
        append(i2).append("\"tabularNumerals\": ").append(cfg.typography.tabularNumerals).append("\n")
        append(i1).append("},\n")

        // componentStyle
        append(i1).append("\"componentStyle\": {\n")
        append(i2).append("\"cornerRadiusDp\": ").append(cfg.componentStyle.cornerRadiusDp).append(",\n")
        append(i2).append("\"borderWidthDp\": ").append(cfg.componentStyle.borderWidthDp).append(",\n")
        append(i2).append("\"shadowElevationDp\": ").append(cfg.componentStyle.shadowElevationDp).append(",\n")
        append(i2).append("\"cardPaddingDp\": ").append(cfg.componentStyle.cardPaddingDp).append(",\n")
        append(i2).append("\"sectionSpacingDp\": ").append(cfg.componentStyle.sectionSpacingDp).append(",\n")
        append(i2).append("\"buttonStyle\": ").append(jsonString(cfg.componentStyle.buttonStyle.name)).append(",\n")
        append(i2).append("\"iconStyle\": ").append(jsonString(cfg.componentStyle.iconStyle.name)).append(",\n")
        append(i2).append("\"knobStyle\": ").append(jsonString(cfg.componentStyle.knobStyle.name)).append(",\n")
        append(i2).append("\"eqSliderStyle\": ").append(jsonString(cfg.componentStyle.eqSliderStyle.name)).append(",\n")
        append(i2).append("\"preampPlacement\": ").append(jsonString(cfg.componentStyle.preampPlacement.name)).append(",\n")
        append(i2).append("\"showNumericEqValues\": ").append(cfg.componentStyle.showNumericEqValues).append(",\n")
        append(i2).append("\"compactDensity\": ").append(cfg.componentStyle.compactDensity).append("\n")
        append(i1).append("},\n")

        // background
        append(i1).append("\"background\": {\n")
        append(i2).append("\"mode\": ").append(jsonString(cfg.background.mode.name)).append(",\n")
        append(i2).append("\"customImageUri\": ").append(cfg.background.customImageUri?.let(::jsonString) ?: "null").append(",\n")
        append(i2).append("\"audioReactiveTint\": ").append(cfg.background.audioReactiveTint).append(",\n")
        append(i2).append("\"backdropAlpha\": ").append(cfg.background.backdropAlpha).append(",\n")
        append(i2).append("\"backdropBlurDp\": ").append(cfg.background.backdropBlurDp).append("\n")
        append(i1).append("},\n")

        // animation
        append(i1).append("\"animation\": {\n")
        append(i2).append("\"enabled\": ").append(cfg.animation.enabled).append(",\n")
        append(i2).append("\"speedMultiplier\": ").append(cfg.animation.speedMultiplier).append(",\n")
        append(i2).append("\"respectReducedMotion\": ").append(cfg.animation.respectReducedMotion).append(",\n")
        append(i2).append("\"transitionCurve\": ").append(jsonString(cfg.animation.transitionCurve.name)).append(",\n")
        append(i2).append("\"audioReactiveGlow\": ").append(cfg.animation.audioReactiveGlow).append("\n")
        append(i1).append("},\n")

        // navigation
        append(i1).append("\"navigation\": {\n")
        append(i2).append("\"bottomTabOrder\": [")
        append(cfg.navigation.bottomTabOrder.joinToString(", ") { jsonString(it.name) })
        append("],\n")
        append(i2).append("\"hiddenBottomTabs\": [")
        append(cfg.navigation.hiddenBottomTabs.joinToString(", ") { jsonString(it.name) })
        append("],\n")
        append(i2).append("\"showNavLabels\": ").append(cfg.navigation.showNavLabels).append(",\n")
        append(i2).append("\"navBarStyle\": ").append(jsonString(cfg.navigation.navBarStyle.name)).append(",\n")
        append(i2).append("\"navBarPosition\": ").append(jsonString(cfg.navigation.navBarPosition.name)).append(",\n")
        append(i2).append("\"customTabLabels\": {")
        append(
            cfg.navigation.customTabLabels.entries.joinToString(", ") { (k, v) ->
                "${jsonString(k.name)}: ${jsonString(v)}"
            }
        )
        append("},\n")
        append(i2).append("\"drawerDestinationOrder\": [")
        append(cfg.navigation.drawerDestinationOrder.joinToString(", ") { jsonString(it) })
        append("],\n")
        append(i2).append("\"hiddenDrawerRoutes\": [")
        append(cfg.navigation.hiddenDrawerRoutes.joinToString(", ") { jsonString(it) })
        append("]\n")
        append(i1).append("},\n")

        // playerHero
        append(i1).append("\"playerHero\": {\n")
        append(i2).append("\"presentationMode\": ").append(jsonString(cfg.playerHero.presentationMode.name)).append(",\n")
        append(i2).append("\"sizePreset\": ").append(jsonString(cfg.playerHero.sizePreset.name)).append(",\n")
        append(i2).append("\"cornerRadiusDp\": ").append(cfg.playerHero.cornerRadiusDp).append(",\n")
        append(i2).append("\"showOverlayHint\": ").append(cfg.playerHero.showOverlayHint).append(",\n")
        append(i2).append("\"expandOnTap\": ").append(cfg.playerHero.expandOnTap).append(",\n")
        append(i2).append("\"showBorder\": ").append(cfg.playerHero.showBorder).append(",\n")
        append(i2).append("\"artVisSwitchStyle\": ").append(jsonString(cfg.playerHero.artVisSwitchStyle.name)).append("\n")
        append(i1).append("},\n")

        // screenLayouts
        append(i1).append("\"screenLayouts\": {\n")
        val layoutEntries = cfg.screenLayouts.entries.toList()
        layoutEntries.forEachIndexed { sIdx, (screen, layout) ->
            append(i2).append(jsonString(screen.name)).append(": [\n")
            layout.slots.forEachIndexed { cIdx, slot ->
                append(i2).append("  {")
                append("\"componentId\": ").append(jsonString(slot.componentId.name)).append(", ")
                append("\"visible\": ").append(slot.visible).append(", ")
                append("\"sizePreset\": ").append(jsonString(slot.sizePreset.name)).append(", ")
                append("\"alignment\": ").append(jsonString(slot.alignment.name)).append(", ")
                append("\"spacingAfterDp\": ").append(slot.spacingAfterDp)
                append("}")
                if (cIdx < layout.slots.lastIndex) append(",")
                append("\n")
            }
            append(i2).append("]")
            if (sIdx < layoutEntries.lastIndex) append(",")
            append("\n")
        }
        append(i1).append("}\n")
        append(indent).append("}")
    }

    private fun jsonString(value: String): String = buildString(value.length + 4) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('"')
    }

    private fun Map<*, *>.str(key: String): String? = this[key] as? String

    private fun Map<*, *>.bool(key: String, default: Boolean): Boolean =
        (this[key] as? Boolean) ?: default

    private fun Map<*, *>.float(key: String, default: Float): Float {
        val v = (this[key] as? Number)?.toFloat() ?: return default
        return if (v.isFinite()) v else default
    }

    private fun Map<*, *>.int(key: String, default: Int): Int =
        (this[key] as? Number)?.toInt() ?: default

    private fun Map<*, *>.hexOrLong(key: String, default: Long): Long {
        val raw = this[key] ?: return default
        return when (raw) {
            is Number -> raw.toLong()
            is String -> raw.trim().removePrefix("#").toLongOrNull(16) ?: default
            else -> default
        }
    }

    private class JsonReader(private val input: String) {
        private var pos = 0

        fun parseValue(depth: Int = 0): Any? {
            if (depth > MAX_NESTING_DEPTH) {
                error("JSON nesting depth exceeds $MAX_NESTING_DEPTH.")
            }
            skipWs()
            if (pos >= input.length) error("Unexpected end of JSON.")
            val result = when (val c = input[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected character '$c' at index $pos.")
            }
            if (depth == 0) {
                skipWs()
                if (pos < input.length) {
                    error("Trailing content at index $pos.")
                }
            }
            return result
        }

        private fun parseObject(depth: Int): Map<String, Any?> {
            pos++ // '{'
            skipWs()
            val map = LinkedHashMap<String, Any?>()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (pos < input.length) {
                skipWs()
                if (pos >= input.length || input[pos] != '"') error("Expected string key at index $pos.")
                val key = parseString()
                skipWs()
                if (pos >= input.length || input[pos] != ':') error("Expected ':' at index $pos.")
                pos++
                val value = parseValue(depth)
                map[key] = value
                skipWs()
                if (pos >= input.length) error("Unterminated object.")
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' at index $pos.")
                }
            }
            error("Unterminated object.")
        }

        private fun parseArray(depth: Int): List<Any?> {
            pos++ // '['
            skipWs()
            val list = ArrayList<Any?>()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return list
            }
            while (pos < input.length) {
                list += parseValue(depth)
                skipWs()
                if (pos >= input.length) error("Unterminated array.")
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at index $pos.")
                }
            }
            error("Unterminated array.")
        }

        private fun parseString(): String {
            pos++ // opening '"'
            val sb = StringBuilder()
            while (pos < input.length) {
                val c = input[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) error("Unterminated escape sequence.")
                        when (val esc = input[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                if (pos + 4 > input.length) error("Invalid unicode escape.")
                                val hex = input.substring(pos, pos + 4).toIntOrNull(16)
                                    ?: error("Invalid unicode escape.")
                                sb.append(hex.toChar())
                                pos += 4
                            }
                            else -> error("Unknown escape '\\$esc'.")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            error("Unterminated string.")
        }

        private fun parseBoolean(): Boolean {
            return if (input.startsWith("true", pos)) {
                pos += 4
                true
            } else if (input.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                error("Invalid boolean at index $pos.")
            }
        }

        private fun parseNull(): Any? {
            if (input.startsWith("null", pos)) {
                pos += 4
                return null
            }
            error("Invalid null literal at index $pos.")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (input[pos] == '-') pos++
            while (pos < input.length && input[pos].isDigit()) pos++
            var isDouble = false
            if (pos < input.length && input[pos] == '.') {
                isDouble = true
                pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isDouble = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            val token = input.substring(start, pos)
            return if (isDouble) {
                token.toDoubleOrNull() ?: error("Invalid floating-point number '$token'.")
            } else {
                token.toLongOrNull() ?: token.toDoubleOrNull() ?: error("Invalid number '$token'.")
            }
        }

        private fun skipWs() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}
