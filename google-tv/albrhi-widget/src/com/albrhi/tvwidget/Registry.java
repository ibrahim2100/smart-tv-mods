package com.albrhi.tvwidget;

import android.content.Context;
import android.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The single place that knows which services exist and what state each is in. The screens never decide it themselves:
 * they ask {@link #show} ("does its section belong on the home screen?") or {@link #state}.
 */
final class Registry {
    private Registry() { }

    private static final List<Module> ALL = new ArrayList<Module>();

    static {
        ALL.add(new Module("lights", "الإضاءة", R.drawable.ic_bulb, "لمبات ذكية: أزرار ومشاهد") {
            @Override boolean supported(Context c) { return true; }
            @Override boolean linked(Context c) { return Lights.configured(c); }
            @Override Runnable setup(final Context c, final View a, final Runnable close) { return QuickSettings.opener("lights", c, a, close); }
        });
        ALL.add(new Module("ac", "المكيف", R.drawable.ic_snow, "التحكم بمكيفك عبر Alexa") {
            @Override boolean supported(Context c) { return true; }
            @Override boolean linked(Context c) { return Ac.hasToken(c); }
            @Override Runnable setup(final Context c, final View a, final Runnable close) { return QuickSettings.opener("ac", c, a, close); }
        });
        ALL.add(new Module("prayer", "مواقيت الصلاة", R.drawable.ic_pin, "تُحسب على التلفزيون بدون إنترنت") {
            @Override boolean supported(Context c) { return true; }
            @Override String uiKey() { return "prayer"; }
            @Override Runnable setup(final Context c, final View a, final Runnable close) { return QuickSettings.opener("prayer", c, a, close); }
            @Override void onToggled(Context c, boolean on) { Prayer.schedule(c); }
        });
        ALL.add(new Module("sports", "المباريات", R.drawable.ic_ball, "بطاقة المباراة القادمة وتنبيهاتها") {
            @Override boolean supported(Context c) { return true; }
            @Override boolean defaultEnabled() { return false; }
            @Override String uiKey() { return "sports"; }
        });
        ALL.add(new Module("weather", "الطقس", R.drawable.ic_sun, "حسب موقعك من الـIP") {
            @Override boolean supported(Context c) { return true; }
            @Override String uiKey() { return "weather"; }
        });
        ALL.add(new Module("airplay", "AirPlay", R.drawable.ic_airplay, "البثّ من آيفون أو ماك") {
            @Override boolean supported(Context c) { return Caps.get(c).airPlay; }
        });
        ALL.add(new Module("inputoffer", "عرض جهاز HDMI", R.drawable.ic_plug, "بطاقة تعرض التحويل لجهاز يشتغل (مثل PS5)") {
            @Override boolean supported(Context c) { return Caps.get(c).liveTv || Caps.get(c).cec; }
            @Override String uiKey() { return "inputoffer"; }
        });
    }

    static List<Module> all() { return Collections.unmodifiableList(ALL); }

    static Module get(String id) {
        for (Module m : ALL) if (m.id.equals(id)) return m;
        return null;
    }

    static ServiceState state(Context c, Module m) {
        boolean supported = m.supported(c);
        if (!supported) return ServiceState.UNSUPPORTED;
        return ServiceState.derive(true, m.linked(c), m.enabled(c), m.healthy(c));
    }

    static ServiceState state(Context c, String id) {
        Module m = get(id);
        return m == null ? ServiceState.UNSUPPORTED : state(c, m);
    }

    /** Does the service's section belong on the home screen and in the menus? Only a working, enabled one. */
    static boolean show(Context c, String id) { return state(c, id).onHome(); }

    /** Services the user can turn on or off (supported ones), for the Services page and the setup. */
    static List<Module> offered(Context c) {
        List<Module> out = new ArrayList<Module>();
        for (Module m : ALL) if (state(c, m) != ServiceState.UNSUPPORTED) out.add(m);
        return out;
    }

    /** One string that changes whenever any service changes state: the home screen compares it to know it must redraw. */
    static String signature(Context c) {
        StringBuilder b = new StringBuilder();
        for (Module m : ALL) b.append(state(c, m).ordinal());
        return b.toString();
    }

    /** The calm word for a state, as shown in Services. */
    static String label(ServiceState s) {
        switch (s) {
            case READY: return "جاهزة";
            case UNLINKED: return "تحتاج ربطًا";
            case DISABLED: return "معطّلة";
            case DEGRADED: return "غير متاحة مؤقتًا";
            default: return "غير مدعومة";
        }
    }
}
