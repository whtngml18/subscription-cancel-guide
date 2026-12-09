package com.whtngml.subscriptionusage;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 한 화면에서 단계에 따라 내용을 바꾼다.
 * 1 연결 코드 입력 → 2 사용 기록 접근 허용 → 3 수집 대상 확인·동의 → 4 전송 상태(지금 보내기, 연결 해제)
 */
public class MainActivity extends Activity {
    private static final int INK = Color.rgb(0x2A, 0x18, 0x40);
    private static final int SOFT = Color.rgb(0x5B, 0x4E, 0x6B);
    private static final int ACCENT = Color.rgb(0x33, 0x1D, 0x45);
    private static final int MINT = Color.rgb(0x5E, 0xD3, 0xC5);
    private static final int ERROR = Color.rgb(0xB4, 0x23, 0x18);

    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private Prefs prefs;
    private LinearLayout page;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(0xF7, 0xF5, 0xFA));
        scroll.setFitsSystemWindows(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(24);
        page.setPadding(pad, dp(32), pad, pad);
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    protected void onDestroy() {
        background.shutdownNow();
        super.onDestroy();
    }

    private void render() {
        page.removeAllViews();
        text("구독 사용 기록", 26, INK, true);
        if (!prefs.linked()) {
            renderLink();
        } else if (!UsageCollector.permitted(this)) {
            renderPermission();
        } else if (!prefs.consented()) {
            renderConsent();
        } else {
            renderStatus();
        }
    }

    // 1단계: 웹 "내 정보 > 연결된 기기"에서 받은 코드를 입력한다
    private void renderLink() {
        step("1 / 3 기기 연결");
        text("구독 안내도 웹의 내 정보 > 연결된 기기에서 받은 8자리 연결 코드를 입력해 주세요.", 16, SOFT, false);
        EditText code = input("연결 코드 (예: K7MZ2Q9R)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, 12);
        EditText name = input("기기 이름", InputType.TYPE_CLASS_TEXT, 50);
        name.setText(Build.MODEL);
        TextView error = text("", 15, ERROR, false);
        Button connect = button("연결하기", true);
        connect.setOnClickListener(view -> {
            connect.setEnabled(false);
            error.setText("연결하는 중…");
            String enteredCode = code.getText().toString();
            String deviceName = name.getText().toString().trim();
            background.execute(() -> {
                try {
                    String token = new DeviceApi(prefs.server()).pair(enteredCode, deviceName);
                    prefs.link(token, deviceName);
                    runOnUiThread(this::render);
                } catch (DeviceApi.ApiException e) {
                    runOnUiThread(() -> { error.setText(e.getMessage()); connect.setEnabled(true); });
                } catch (Exception e) {
                    runOnUiThread(() -> { error.setText("서버에 연결하지 못했어요. 인터넷 연결을 확인해 주세요."); connect.setEnabled(true); });
                }
            });
        });
    }

    // 2단계: 사용 기록 접근은 앱이 대신 켤 수 없어 설정 화면을 열어 준다
    private void renderPermission() {
        step("2 / 3 사용 기록 접근 허용");
        text("구독 앱을 얼마나 썼는지 알려면 휴대폰의 \"사용 기록 접근\"을 허용해야 해요. 설정 화면에서 '구독 사용 기록'을 찾아 켜 주세요.", 16, SOFT, false);
        Button open = button("설정 열기", true);
        open.setOnClickListener(view -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        disconnectButton();
    }

    // 3단계: 무엇을 보내는지 보여 주고 동의를 받는다
    private void renderConsent() {
        step("3 / 3 보낼 내용 확인");
        text("내 구독에 등록한 서비스의 앱만, 날짜별로 몇 분·몇 번 썼는지만 보내요. 다른 앱 목록, 앱 안에서 본 내용, 시각별 기록은 보내지 않아요.", 16, SOFT, false);
        TextView list = text("수집 대상을 불러오는 중…", 16, INK, false);
        Button agree = button("동의하고 시작", true);
        agree.setEnabled(false);
        background.execute(() -> {
            try {
                List<DeviceApi.Target> targets = new DeviceApi(prefs.server()).targets(prefs.token());
                StringBuilder names = new StringBuilder("수집 대상\n");
                for (DeviceApi.Target target : targets) names.append("• ").append(target.serviceName).append("  (").append(target.packageName).append(")\n");
                if (targets.isEmpty()) names.append("아직 없어요. 웹의 내 구독에 서비스를 등록하면 여기에 나와요.");
                runOnUiThread(() -> { list.setText(names.toString().trim()); agree.setEnabled(true); });
            } catch (Exception e) {
                runOnUiThread(() -> list.setText("수집 대상을 불러오지 못했어요: " + e.getMessage()));
            }
        });
        agree.setOnClickListener(view -> {
            prefs.consent();
            SyncWorker.scheduleDaily(this);
            sendNow();
        });
        disconnectButton();
    }

    // 4단계: 마지막 전송 결과, 지금 보내기, 연결 해제
    private void renderStatus() {
        step("연결됨 · " + prefs.deviceName());
        text("하루에 한 번 지난 7일 사용 기록을 자동으로 보내요. 웹의 내 구독 > 사용 기록에서 확인할 수 있어요.", 16, SOFT, false);
        String when = prefs.lastSentAt() == 0 ? "아직 보내지 않았어요"
                : new SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA).format(new Date(prefs.lastSentAt()));
        card("마지막 전송", when + (prefs.lastResult() == null ? "" : "\n" + prefs.lastResult()));
        Button send = button("지금 보내기", true);
        send.setOnClickListener(view -> sendNow());
        disconnectButton();
    }

    private void sendNow() {
        page.removeAllViews();
        text("구독 사용 기록", 26, INK, true);
        text("보내는 중…", 16, SOFT, false);
        background.execute(() -> {
            String result = SyncWorker.sync(this, prefs);
            prefs.saveResult(result);
            runOnUiThread(this::render);
        });
    }

    private void disconnectButton() {
        Button disconnect = button("연결 해제", false);
        disconnect.setOnClickListener(view -> background.execute(() -> {
            String token = prefs.token();
            try {
                if (token != null) new DeviceApi(prefs.server()).unpair(token);
            } catch (Exception ignored) {
                // 서버에 닿지 않아도 이 기기에서는 해제한다
            }
            SyncWorker.cancelDaily(this);
            prefs.clear();
            runOnUiThread(this::render);
        }));
    }

    // ---------- 화면 조각 ----------

    private void step(String label) {
        TextView view = text(label, 14, ACCENT, true);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(MINT);
        pill.setCornerRadius(dp(20));
        view.setBackground(pill);
        view.setPadding(dp(14), dp(6), dp(14), dp(6));
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) view.getLayoutParams();
        params.width = LinearLayout.LayoutParams.WRAP_CONTENT;
        params.topMargin = dp(16);
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setLineSpacing(0, 1.25f);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        page.addView(view, params);
        return view;
    }

    private void card(String title, String body) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.WHITE);
        background.setCornerRadius(dp(16));
        background.setStroke(dp(1), Color.rgb(0xE3, 0xDC, 0xEC));
        box.setBackground(background);
        box.setPadding(dp(18), dp(16), dp(18), dp(16));
        TextView head = new TextView(this);
        head.setText(title);
        head.setTextSize(14);
        head.setTextColor(SOFT);
        TextView value = new TextView(this);
        value.setText(body);
        value.setTextSize(17);
        value.setTextColor(INK);
        value.setLineSpacing(0, 1.25f);
        box.addView(head);
        box.addView(value);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(16);
        page.addView(box, params);
    }

    private EditText input(String hint, int type, int maxLength) {
        EditText view = new EditText(this);
        view.setHint(hint);
        view.setInputType(type);
        view.setSingleLine(true);
        view.setTextSize(18);
        view.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        page.addView(view, params);
        return view;
    }

    private Button button(String label, boolean primary) {
        Button view = new Button(this);
        view.setText(label);
        view.setAllCaps(false);
        view.setTextSize(17);
        view.setGravity(Gravity.CENTER);
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(14));
        if (primary) {
            background.setColor(ACCENT);
            view.setTextColor(Color.WHITE);
        } else {
            background.setColor(Color.WHITE);
            background.setStroke(dp(1), Color.rgb(0xD5, 0xCC, 0xE2));
            view.setTextColor(INK);
        }
        view.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        params.topMargin = dp(16);
        page.addView(view, params);
        view.setVisibility(View.VISIBLE);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
