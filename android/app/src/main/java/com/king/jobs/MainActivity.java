package com.king.jobs;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int INK = Color.rgb(27, 45, 54);
    private static final int MUTED = Color.rgb(93, 111, 119);
    private static final int ACCENT = Color.rgb(0, 111, 97);

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private EditText keywordInput;
    private EditText locationInput;
    private Button searchButton;
    private TextView statusView;
    private LinearLayout resultsList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(createContent());
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private View createContent() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(247, 249, 248));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(28), dp(24), dp(32));
        scroll.addView(content);

        TextView eyebrow = text("FEDERAL JOB SEARCH", 12, MUTED);
        eyebrow.setLetterSpacing(0.08f);
        content.addView(eyebrow);

        TextView title = text("Find your next opportunity", 28, INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setPadding(0, dp(8), 0, dp(6));
        content.addView(title);

        TextView description = text(
            "Search official U.S. government openings from USAJOBS.",
            15,
            MUTED
        );
        content.addView(description);

        keywordInput = input("Job title or keyword");
        keywordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        addField(content, "WHAT", keywordInput);

        locationInput = input("City, state, or ZIP code");
        locationInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        addField(content, "WHERE", locationInput);

        searchButton = new Button(this);
        searchButton.setText("Search federal jobs");
        searchButton.setTextColor(Color.WHITE);
        searchButton.setAllCaps(false);
        searchButton.setTextSize(16);
        searchButton.setBackground(tintedRoundRect(ACCENT, dp(12)));
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(52)
        );
        buttonParams.topMargin = dp(18);
        content.addView(searchButton, buttonParams);
        searchButton.setOnClickListener(view -> searchJobs());

        statusView = text(
            "Search is free. Applications open on the official USAJOBS website.",
            14,
            MUTED
        );
        statusView.setPadding(0, dp(16), 0, dp(12));
        content.addView(statusView);

        resultsList = new LinearLayout(this);
        resultsList.setOrientation(LinearLayout.VERTICAL);
        content.addView(resultsList);

        return scroll;
    }

    private void addField(LinearLayout parent, String label, EditText field) {
        TextView caption = text(label, 12, MUTED);
        caption.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        captionParams.topMargin = dp(22);
        parent.addView(caption, captionParams);

        field.setTextSize(16);
        field.setSingleLine(true);
        field.setPadding(dp(14), 0, dp(14), 0);
        field.setTextColor(INK);
        field.setHintTextColor(MUTED);
        field.setBackground(tintedRoundRect(Color.WHITE, dp(10)));
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(50)
        );
        fieldParams.topMargin = dp(8);
        parent.addView(field, fieldParams);
    }

    private EditText input(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        return field;
    }

    private TextView text(String value, int sizeSp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        return view;
    }

    private GradientDrawable tintedRoundRect(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(radius);
        if (color == Color.WHITE) {
            background.setStroke(dp(1), Color.rgb(221, 229, 226));
        }
        return background;
    }

    private void searchJobs() {
        String keyword = keywordInput.getText().toString().trim();
        String location = locationInput.getText().toString().trim();
        if (keyword.isEmpty() && location.isEmpty()) {
            statusView.setText("Enter a job keyword or location to search.");
            return;
        }

        hideKeyboard();
        searchButton.setEnabled(false);
        statusView.setText("Searching USAJOBS…");
        resultsList.removeAllViews();

        executor.execute(() -> {
            try {
                JSONObject payload = fetchJobs(keyword, location);
                JSONArray jobs = payload.optJSONArray("jobs");
                int count = jobs == null ? 0 : jobs.length();
                runOnUiThread(() -> {
                    searchButton.setEnabled(true);
                    if (count == 0) {
                        statusView.setText("No matching openings found. Try a broader search.");
                        return;
                    }
                    statusView.setText("Showing " + count + " of "
                        + payload.optInt("total", count) + " matching openings.");
                    for (int i = 0; i < count; i++) {
                        JSONObject job = jobs.optJSONObject(i);
                        if (job != null) addJobCard(job);
                    }
                });
            } catch (IOException | JSONException error) {
                runOnUiThread(() -> {
                    searchButton.setEnabled(true);
                    statusView.setText(error.getMessage() == null
                        ? "Search failed. Please try again."
                        : error.getMessage());
                });
            }
        });
    }

    private JSONObject fetchJobs(String keyword, String location) throws IOException, JSONException {
        Uri.Builder uri = Uri.parse(BuildConfig.API_BASE_URL.replaceAll("/+$", ""))
            .buildUpon()
            .appendPath("api")
            .appendPath("jobs");
        if (!keyword.isEmpty()) uri.appendQueryParameter("keyword", keyword);
        if (!location.isEmpty()) uri.appendQueryParameter("location", location);

        HttpURLConnection connection = (HttpURLConnection) new URL(uri.build().toString()).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        connection.setRequestProperty("Accept", "application/json");
        try {
            int status = connection.getResponseCode();
            InputStream body = status >= 200 && status < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
            String responseText = readText(body);
            JSONObject payload = new JSONObject(responseText);
            if (status < 200 || status >= 300) {
                throw new IOException(payload.optString("error", "Search failed with HTTP " + status + "."));
            }
            return payload;
        } finally {
            connection.disconnect();
        }
    }

    private String readText(InputStream stream) throws IOException {
        if (stream == null) return "";
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(stream, StandardCharsets.UTF_8)
        )) {
            String line;
            while ((line = reader.readLine()) != null) text.append(line);
        }
        return text.toString();
    }

    private void addJobCard(JSONObject job) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(tintedRoundRect(Color.WHITE, dp(12)));

        TextView title = text(job.optString("title", "Federal job opening"), 18, INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(title);

        addCardLine(card, job.optString("organization", ""));
        addCardLine(card, job.optString("location", ""));
        String salary = job.optString("salary", "");
        if (!salary.isEmpty()) addCardLine(card, salary);
        String closeDate = job.optString("closeDate", "");
        if (!closeDate.isEmpty()) addCardLine(card, "Apply by " + closeDate);

        TextView apply = text("View on USAJOBS  ›", 14, ACCENT);
        apply.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        apply.setPadding(0, dp(14), 0, 0);
        apply.setGravity(Gravity.START);
        String targetUrl = job.optString("url", "");
        apply.setOnClickListener(view -> openListing(targetUrl));
        card.addView(apply);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = dp(12);
        resultsList.addView(card, cardParams);
    }

    private void addCardLine(LinearLayout card, String value) {
        if (value.isEmpty()) return;
        TextView line = text(value, 14, MUTED);
        line.setPadding(0, dp(8), 0, 0);
        card.addView(line);
    }

    private void openListing(String targetUrl) {
        Uri uri = Uri.parse(targetUrl);
        String scheme = uri.getScheme();
        if (!uri.isHierarchical() || !("https".equalsIgnoreCase(scheme)
            || "http".equalsIgnoreCase(scheme))) {
            statusView.setText("This listing does not have a valid application link.");
            return;
        }
        startActivity(new Intent(Intent.ACTION_VIEW, uri));
    }

    private void hideKeyboard() {
        InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        View focus = getCurrentFocus();
        if (manager != null && focus != null) manager.hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
