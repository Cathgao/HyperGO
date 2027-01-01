package com.eggfine.hypergo.hook.rules.systemui

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.view.View
import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.rules.systemui.shade.ShadeCardsStrategy
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.lang.reflect.Executable
import java.lang.reflect.Proxy
import java.net.URLClassLoader
import java.nio.file.Files
import javax.tools.ToolProvider

/** Glass and blur round a card in different ways. Whoever changes the material has to change that too, or its corners are square. */
class ShadeCardsGlassTest {
    private val folder: File = Files.createTempDirectory("cards").toFile()
    private val loader: ClassLoader by lazy {
        val files = SOURCES.map { source ->
            val name = Regex("""package ([\w.]+);.*?class (\w+)""").find(source)!!.groupValues.let { "${it[1]}.${it[2]}" }
            File(folder, name.replace('.', '/') + ".java").apply { parentFile!!.mkdirs(); writeText(source) }.path
        }
        val android = File(View::class.java.protectionDomain.codeSource.location.toURI()).path
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-nowarn", "-proc:none", "-cp", android, "-d", folder.path, *files.toTypedArray()))
        URLClassLoader(arrayOf(folder.toURI().toURL()), javaClass.classLoader)
    }
    private val hooks = HashMap<Executable, XposedInterface.Hooker>()

    private val context = object : ContextWrapper(null) {
        private val day = object : Resources(null, null, null) {
            override fun getConfiguration() = Configuration()
        }

        override fun getResources(): Resources = day
    }

    @Before
    fun start() {
        ReflectHelper.clearCaches()
        val module = object : XposedModule() {}
        module.attachFramework(fake<XposedInterface> { name, args ->
            when (name) {
                "getRemotePreferences" -> MapPreferences(mapOf("ncc_shade_cards" to true))
                "hook" -> builder(args[0] as Executable)
                "deoptimize" -> true
                else -> null
            }
        }) { }
        ShadeCardsStrategy().install(module, loader, HookConfigStore(module).apply { init() })
    }

    @After
    fun forget() {
        ReflectHelper.clearCaches()
        folder.deleteRecursively()
    }

    private fun builder(executable: Executable): XposedInterface.HookBuilder {
        lateinit var builder: XposedInterface.HookBuilder
        builder = fake { name, args ->
            if (name == "intercept") fake<XposedInterface.HookHandle> { _, _ -> null }.also { hooks[executable] = args[0] as XposedInterface.Hooker } else builder
        }
        return builder
    }

    private inline fun <reified T> fake(crossinline answer: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args.orEmpty()) } as T

    /** Calls [name] of [target] as HyperOS does. */
    private fun call(target: Any, name: String, vararg args: Any?) {
        val method = target.javaClass.declaredMethods.single { it.name == name }
        val hooker = hooks[method] ?: return method.invoke(target, *args).let { }
        hooker.intercept(fake<XposedInterface.Chain> { what, index ->
            when (what) {
                "getThisObject" -> target
                "getArg" -> args[index[0] as Int]
                else -> method.invoke(target, *args)
            }
        })
    }

    private fun new(name: String, vararg args: Any?) = loader.loadClass(name).declaredConstructors.single().newInstance(*args)

    private fun paint(effect: String, card: Any) = call(new("$EFFECTS.$effect"), "apply", card, context as Context)

    private fun lookOf(card: Any) = card.javaClass.getField("ground").get(card).toString()

    private fun goToAlwaysOn(card: Any) {
        val injector = card.javaClass.getMethod("getInjector").invoke(card)
        val listener = new("$ROW.ExpandableNotificationRowInjector\$MiuiRowFullAodListener", injector)
        call(listener, "updateFullAodAnimState", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, null, null, true, 1f)
    }

    @Test
    fun `a card of glass is rounded like blur while it has the colour of Flyme`() {
        val card = new("$ROW.ExpandableNotificationRow")
        paint("NotificationRowGlassEffect", card)
        assertEquals("material 0, corners of blur", lookOf(card))
        paint("NotificationRowGlassOnKeyguardEffect", card)
        assertEquals("material 1, corners of glass", lookOf(card))
    }

    @Test
    fun `it is rounded like glass on the way to the always-on display, where no effect is asked`() {
        val card = new("$ROW.ExpandableNotificationRow")
        paint("NotificationRowGlassEffect", card)
        repeat(2) {
            goToAlwaysOn(card)
            assertEquals("material 1, corners of glass", lookOf(card))
        }
        paint("NotificationRowGlassEffect", card)
        assertEquals("material 0, corners of blur", lookOf(card))
    }

    @Test
    fun `a card that was never painted goes there as ever`() {
        val card = new("$ROW.ExpandableNotificationRow")
        paint("NotificationRowGlassOnKeyguardEffect", card)
        paint("NotificationRowGlassEffect", new("$ROW.ExpandableNotificationRow"))
        goToAlwaysOn(card)
        assertEquals("material 1, corners of glass", lookOf(card))
    }

    private companion object {
        const val ROW = "com.android.systemui.statusbar.notification.row"
        const val EFFECTS = "com.android.systemui.statusbar.notification.style.vieweffect"

        /** What an effect for glass does, and what it leaves to the view because that remembers the material. */
        const val PAINT = "{ var ground = ((com.android.systemui.statusbar.notification.row.ExpandableNotificationRow) card).ground; " +
            "ground.mNotificationBackgroundViewInjector.ensureOutlineProvider(); com.miui.systemui.util.MiGlassCompat.setMiViewMaterialTypeCompat(1, ground); }"

        /** As in HyperOS 4.0.6 and 4.0.10, on a phone that is set to glass. */
        val SOURCES = listOf(
            """package com.miui.systemui.util; public class MiGlassCompat {
                public static void setMiViewMaterialTypeCompat(int type, android.view.View view) { ((com.android.systemui.statusbar.notification.row.NotificationBackgroundView) view).material = type; }
            }""",
            """package com.miui.systemui.util; import com.android.systemui.statusbar.notification.row.NotificationBackgroundView; public class MiBlurCompat {
                public static void setBlurOutlineEnable(android.view.View view, boolean isOn) { ((NotificationBackgroundView) view).blur = isOn; }
                public static void setGlassOutlineEnable(android.view.View view, boolean isOn) { ((NotificationBackgroundView) view).glass = isOn; }
                public static void setMiBackgroundBlendColors(android.view.View view, int[] colors, float alpha) { }
            }""",
            """package $ROW; public class NotificationBackgroundView extends android.view.View {
                public int material; public boolean blur, glass;
                public NotificationBackgroundViewInjectorImpl mNotificationBackgroundViewInjector = new NotificationBackgroundViewInjectorImpl(this);
                public NotificationBackgroundView() { super(null); }
                public String toString() { return "material " + material + ", corners of" + (blur ? " blur" : "") + (glass ? " glass" : ""); }
            }""",
            """package $ROW; import com.miui.systemui.util.MiBlurCompat; public class NotificationBackgroundViewInjectorImpl {
                private final NotificationBackgroundView view; public Object lastMaterialType;
                NotificationBackgroundViewInjectorImpl(NotificationBackgroundView view) { this.view = view; }
                public void ensureOutlineProvider() {
                    if (lastMaterialType == "glass") return;
                    lastMaterialType = "glass";
                    MiBlurCompat.setBlurOutlineEnable(view, false);
                    MiBlurCompat.setGlassOutlineEnable(view, true);
                }
            }""",
            """package $ROW; public class ExpandableNotificationRow extends android.view.View {
                public boolean mOnKeyguard; public NotificationBackgroundView ground = new NotificationBackgroundView();
                private final ExpandableNotificationRowInjector injector = new ExpandableNotificationRowInjector(this);
                public ExpandableNotificationRow() { super(null); }
                public ExpandableNotificationRowInjector getInjector() { return injector; }
            }""",
            """package $ROW; public class ExpandableNotificationRowInjector {
                public final ExpandableNotificationRow view;
                ExpandableNotificationRowInjector(ExpandableNotificationRow view) { this.view = view; }
                public NotificationBackgroundView getBackgroundNormal() { return view.ground; }
                public class MiuiRowFullAodListener {
                    public MiuiRowFullAodListener() { }
                    public void updateFullAodAnimState(int a, int b, int c, int d, int e, int f, int g, int h, int i, int j, float[] k, float[] l, boolean isGlass, float m) {
                        Object card = view;
                        $PAINT
                    }
                }
            }""",
            "package $EFFECTS; public class NotificationRowGlassEffect { public void apply(Object card, android.content.Context context) $PAINT }",
            "package $EFFECTS; public class NotificationRowGlassOnKeyguardEffect { public void apply(Object card, android.content.Context context) $PAINT }"
        )
    }
}
