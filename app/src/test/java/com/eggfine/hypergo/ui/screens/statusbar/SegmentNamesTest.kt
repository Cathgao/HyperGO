package com.eggfine.hypergo.ui.screens.statusbar

import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.SegmentCodec
import com.eggfine.hypergo.hook.core.SegmentTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** The list of segments says what each of them shows. Their code is only where it is edited. */
class SegmentNamesTest {
    private val ids = R.string::class.java.fields.associate { it.getInt(null) to it.name }

    private fun names(folder: String, locale: Locale): SegmentNames {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml")).documentElement.childNodes
        val texts = (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
            .associate { it.getAttribute("name") to it.textContent.removeSurrounding("\"").replace("\\'", "'") }
        return SegmentNames(locale, dayText = { "${it.monthValue}月${it.dayOfMonth}日" }) { id, values ->
            val text = texts.getValue(ids.getValue(id))
            if (values.isEmpty()) text else text.format(locale, *values)
        }
    }

    private val chinese = names("values-zh-rCN", Locale.SIMPLIFIED_CHINESE)
    private val english = names("values", Locale.ENGLISH)

    private val tokens = mapOf(
        "{HH:mm}" to "时间", "{h:mm}" to "时间", "{ss}" to "秒", "{a}" to "上下午", "{M/d}" to "日期", "{yyyy/M}" to "日期", "{EEE}" to "星期",
        "{HH}" to "小时", "{h}" to "小时", "{mm}" to "分钟", "{yyyy}" to "年", "{MM}" to "月", "{LLLL}" to "月", "{d}" to "日", "{dd日}" to "日",
        "{D}" to "一年中的第几天", "{w}" to "第几周", "{z}" to "时区",
        "{lunar}" to "农历", "{lunar_day}" to "农历日", "{lunar_year}" to "干支年", "{zodiac}" to "生肖", "{term}" to "节气", "{shichen}" to "时辰",
        "{battery}" to "电量", "{temp}" to "电池温度", "{power}" to "功率", "{current}" to "电流", "{volt}" to "电压",
        "{weather}" to "天气", "{weather_temp}" to "气温", "{weather_high}" to "今日最高气温", "{weather_low}" to "今日最低气温",
        "{days:L01-01}" to "距春节天数", "{days:L08-15}" to "距中秋天数", "{days:L12-last}" to "距除夕天数",
        "{days:10-01}" to "距国庆天数", "{days:01-01}" to "距元旦天数",
        "{days:05-20}" to "距5月20日天数", "{days:L05-05}" to "距农历五月初五天数", "{days:L12-08}" to "距农历腊月初八天数", "{days:02-last}" to "倒数天数", "{days:06-31}" to "倒数天数"
    )

    @Test
    fun everyTokenHasAName() {
        for ((token, name) in tokens) assertEquals(token, name, chinese.nameOf(token))
        // Those that the sheet offers, and all that SegmentTokens knows by name.
        val editor = File("src/main/java/com/eggfine/hypergo/ui/screens/statusbar/SegmentEditor.kt").readText()
        val offered = Regex("""TokenChip\("([^"]+)", R\.string\.(\w+)\)""").findAll(editor).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertEquals(24, offered.size)
        for ((token, label) in offered) {
            assertTrue(token, token in tokens)
            assertEquals(token, text("values-zh-rCN", label), chinese.nameOf(token))
        }
        val source = File("src/main/java/com/eggfine/hypergo/hook/core/SegmentTokens.kt").readText()
        val known = Regex("""    const val [A-Z_]+ = "(\w+)"""").findAll(source).map { "{${it.groupValues[1]}}" }.toList()
        assertEquals(15, known.size)
        assertEquals(emptyList<String>(), known - tokens.keys)
    }

    private fun text(folder: String, name: String) =
        Regex("""<string name="$name">([^<]*)</string>""").find(File("src/main/res/$folder/strings.xml").readText())!!.groupValues[1]

    @Test
    fun severalTokensAreNamedOnceInTheirOrder() {
        assertEquals("日期和星期", chinese.nameOf("{M/d EEE}"))
        assertEquals("星期和日期", chinese.nameOf("{EEE M/d}"))
        assertEquals("时间", chinese.nameOf("{HH}:{mm}"))
        assertEquals("时间和秒", chinese.nameOf("{HH:mm:ss}"))
        assertEquals("上下午和时间", chinese.nameOf("{a h:mm}"))
        assertEquals("日期、星期和农历", chinese.nameOf("{M月d日 EEEE} {lunar}"))
        assertEquals("电量和电池温度", chinese.nameOf("{battery}% | {temp}°C"))
        assertEquals("Date and weekday", english.nameOf("{M/d EEE}"))
        assertEquals("Date, weekday and lunar date", english.nameOf("{M/d EEE} {lunar}"))
        assertEquals("Time and AM/PM", english.nameOf("{h:mm a}"))
        assertEquals("Datum und Wochentag", names("values-de", Locale.GERMAN).nameOf("{M/d EEE}"))
    }

    @Test
    fun aPartOfTheTimeOrTheDateHasItsOwnName() {
        assertEquals("小时和秒", chinese.nameOf("{HH} {ss}"))
        assertEquals("分钟和秒", chinese.nameOf("{mm:ss}"))
        assertEquals("月和星期", chinese.nameOf("{MMM EEE}"))
        assertEquals("日期和小时", chinese.nameOf("{MM}{dd} {HH}"))
        assertEquals("时间和日", chinese.nameOf("{HH} {d} {mm}"))
        assertEquals("Hours and seconds", english.nameOf("{HH} {ss}"))
    }

    @Test
    fun theSameNameTwiceAlsoSaysWhatIsShown() {
        fun apart(vararg segments: Pair<String, String>) = chinese.tellingApart(segments.map { it.first }, segments.map { it.second })
        assertEquals(listOf("小时", "分钟", "月", "日"), apart("{HH}" to "18", "{mm}" to "05", "{M月}" to "9月", "{d}" to "1"))
        assertEquals(listOf("时间 18:05", "星期", "时间 6:05"), apart("{HH:mm}" to "18:05", "{EEE}" to "周一", "{h:mm}" to " 6:05 "))
        // Nothing to say, and words that are their own name.
        assertEquals(listOf("天气", "天气 晴"), apart("{weather}" to "", "{weather}" to "晴"))
        assertEquals(listOf("|", "|"), apart("|" to "|", " | " to " | "))
    }

    @Test
    fun wordsAroundATokenAreLeftToTheValueNextToTheName() {
        assertEquals("距春节天数", chinese.nameOf("距春节还有 {days:L01-01} 天"))
        assertEquals("电量", chinese.nameOf("电量 {battery}%"))
        assertEquals("时间", chinese.nameOf("{'am' HH:mm}"))
    }

    @Test
    fun wordsAloneAreTheirOwnName() {
        assertEquals("HyperGO", chinese.nameOf(" HyperGO "))
        assertEquals("|", chinese.nameOf(" | "))
        assertEquals("a } b", chinese.nameOf("a } b"))
        assertEquals("Hello", chinese.nameOf("{'Hello'}"))
        assertEquals("（空）", chinese.nameOf(" "))
    }

    @Test
    fun aWrongTokenIsNotShownAsCode() {
        for (text in listOf("{foo_bar}", "{}", "{days:99}", "{battery", "{{foo}}")) assertEquals(text, "无法识别的变量", chinese.nameOf(text))
        assertEquals("时间和无法识别的变量", chinese.nameOf("{HH:mm} {foo_bar}"))
    }

    @Test
    fun noNameHasABrace() {
        for (folder in File("src/main/res").listFiles { file -> File(file, "strings.xml").exists() }!!) {
            val names = names(folder.name, Locale.ROOT)
            for (token in tokens.keys) assertFalse("$token in ${folder.name}", names.nameOf(token).any { it in "{}" } || names.nameOf(token).isBlank())
        }
    }

    @Test
    fun styleIsInWords() {
        fun styles(code: String, names: SegmentNames = chinese) = SegmentCodec.decode(code).text.let { text -> text.segments.indices.map { names.styleOf(text, it) } }
        assertEquals(listOf("第 1 行、字号 13、加粗", "第 2 行、字号 8.5、粗细 500"), styles("{HH:mm} | size=13 weight=600 br\n{M/d EEE} | size=8.5 weight=500"))
        assertEquals(listOf("Line 1, size 13, bold", "Line 2"), styles("{HH:mm} | size=13 weight=700 br\n{M/d EEE}", english))
        // One line does not need a number, and a line break behind the last segment makes no other.
        assertEquals(listOf(null, "固定颜色、背景"), styles("{HH:mm}\n{ss} | color=#FF8800 bg=#333482FF br"))
        assertEquals(listOf("第 1 行", "第 1 行", "第 2 行"), styles("a\nb | br\nc"))
        assertNull(chinese.styleOf(SegmentCodec.decode("a").text, 0))
    }

    @Test
    fun everyPatternLetterIsNamed() {
        for (letter in "GyYMLdHkKhmsSEuDFwWazZX") assertTrue("$letter", SegmentTokens.contentOf("{$letter}").single() is SegmentTokens.Content.Field)
    }
}
