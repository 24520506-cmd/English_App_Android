package com.example.english_app;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.english_app.api.AuthRepository;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public class WritingFeedbackActivity extends LearningBaseActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String attemptId;
    private TextView subtitle;
    private LinearLayout column;
    private boolean loading;
    private final Runnable poll = this::loadFeedback;

    @Override protected int layout() { return R.layout.activity_writing_feedback; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
        column = findViewById(R.id.contentColumn);
        subtitle = findViewById(R.id.subtitle);
        findViewById(R.id.revise).setVisibility(View.GONE);
        hideSampleCards();
        findViewById(R.id.history).setOnClickListener(v -> {
            Intent intent = new Intent(this, ProgressRankingActivity.class);
            intent.putExtra(ProgressRankingActivity.EXTRA_SCREEN, ProgressRankingActivity.SCREEN_HISTORY);
            startActivity(intent);
        });
        if (attemptId == null) {
            subtitle.setText("Mở nhận xét từ màn hình hoàn thành bài học để xem dữ liệu của bạn.");
            return;
        }
        loadFeedback();
    }

    private void loadFeedback() {
        if (attemptId == null || loading || isFinishing()) return;
        loading = true;
        subtitle.setText("Đang tải nhận xét từ máy chủ…");
        AuthRepository.get(this).writingFeedback(attemptId, new AuthRepository.Result<JsonObject>() {
            @Override public void success(JsonObject response) {
                loading = false;
                if (isFinishing()) return;
                render(response);
            }
            @Override public void failure(String code, String message) {
                loading = false;
                if (!isFinishing()) subtitle.setText(message == null ? "Không tải được nhận xét." : message);
            }
        });
    }

    private void render(JsonObject response) {
        JsonArray jobs = array(response, "jobs");
        JsonArray versions = array(response, "writing_versions");
        arrayFromResponse = versions;
        boolean anyPending = false;
        boolean shouldPoll = false;
        boolean anyReady = false;
        boolean firstBound = false;
        JsonObject firstReady = null;
        JsonObject firstJob = null;
        hideSampleCards();
        removeDynamicCards();
        int insertAt = column.indexOfChild(findViewById(R.id.revise));
        if (insertAt < 0) insertAt = column.getChildCount();

        for (JsonElement element : jobs) {
            if (!element.isJsonObject()) continue;
            JsonObject job = element.getAsJsonObject();
            String kind = value(job, "job_kind", "initial");
            String promptId = value(job, "prompt_id", "");
            int version = number(job, "version");
            String state = value(job, "status", "queued");
            anyPending |= "queued".equals(state) || "processing".equals(state)
                || "retryable_error".equals(state) || "deferred_quota".equals(state);
            shouldPoll |= "queued".equals(state) || "processing".equals(state) || "retryable_error".equals(state);
            anyReady |= "ready".equals(state) && "initial".equals(kind);
            JsonObject original = findVersion(versions, promptId, 1);
            JsonObject corrected = findVersion(versions, promptId, 2);
            JsonObject feedback = firstObject(array(job, "feedback"));
            if (!firstBound) {
                bindPrimary(original, feedback, state);
                firstBound = true;
                firstJob = job;
                if ("ready".equals(state) && "initial".equals(kind)) firstReady = job;
            } else {
                LinearLayout card = card();
                card.addView(text("Tình huống " + (column.getChildCount() + 1), 15, 0xfff8c957, true));
                card.addView(text("Bản gốc: " + value(original, "text", ""), 14, 0xfff7f8ff, false));
                card.addView(text(stateLabel(state), 13, 0xffc4cde8, false));
                appendFeedback(card, feedback);
                if (corrected != null) card.addView(text("Bản sửa: " + value(corrected, "text", ""), 14, 0xff77e5c2, false));
                addJobActions(card, job, kind, promptId, state, version);
                column.addView(card, insertAt++);
                if (firstReady == null && "ready".equals(state) && "initial".equals(kind)) firstReady = job;
            }
        }

        if (jobs.size() == 0) {
            subtitle.setText("Chưa có job nhận xét cho lượt học này.");
        } else if (anyPending) {
            subtitle.setText("Nhận xét đang được xử lý. Bài học của bạn đã hoàn thành.");
            handler.removeCallbacks(poll);
            if (shouldPoll) handler.postDelayed(poll, 8000L);
        } else if (anyReady) {
            subtitle.setText("Nhận xét được tạo từ bài viết đã nộp.");
        } else subtitle.setText("Máy chủ chưa tạo được nhận xét cho bài viết này.");

        View revise = findViewById(R.id.revise);
        if (firstReady != null && revise != null
            && findVersion(versions, value(firstReady, "prompt_id", ""), 2) == null) {
            JsonObject selected = firstReady;
            revise.setVisibility(View.VISIBLE);
            revise.setOnClickListener(v -> openRevision(selected,
                findVersion(versions, value(selected, "prompt_id", ""), 1)));
        }
        if (firstJob != null && "failed".equals(value(firstJob, "status", ""))) {
            String jobId = value(firstJob, "job_id", "");
            TextView retry = text(jobId.isEmpty()
                ? "Không thể thử lại vì phản hồi chưa có mã job." : "Thử tạo nhận xét lại", 14, 0xff77e5c2, true);
            if (!jobId.isEmpty()) {
                JsonObject failedJob = firstJob;
                retry.setOnClickListener(v -> retry(failedJob));
            }
            column.addView(retry, insertAt);
        }
    }

    private void bindPrimary(JsonObject original, JsonObject feedback, String state) {
        for (int id : new int[]{R.id.original, R.id.grammar, R.id.usage, R.id.natural}) {
            View view = findViewById(id); if (view != null) view.setVisibility(View.VISIBLE);
        }
        ((TextView) findViewById(R.id.eyebrow)).setText(stateLabel(state).toUpperCase(java.util.Locale.ROOT));
        ((TextView) findViewById(R.id.originalBody)).setText(value(original, "text", "Không có bản viết gốc."));
        ((TextView) findViewById(R.id.grammarBody)).setText(value(feedback, "grammar_feedback", pendingText(state)));
        ((TextView) findViewById(R.id.usageBody)).setText(value(feedback, "usage_feedback", pendingText(state)));
        String natural = value(feedback, "naturalness_feedback", "");
        String suggestion = value(feedback, "suggested_sentence", "");
        if (!suggestion.isEmpty()) natural += "\nGợi ý: " + suggestion;
        ((TextView) findViewById(R.id.naturalBody)).setText(natural.isEmpty() ? pendingText(state) : natural);
    }

    private void appendFeedback(LinearLayout card, JsonObject feedback) {
        if (feedback == null) return;
        for (String key : new String[]{"grammar_feedback", "usage_feedback", "naturalness_feedback"}) {
            String value = value(feedback, key, "");
            if (!value.isEmpty()) card.addView(text(value, 13, 0xffc4cde8, false));
        }
        String suggestion = value(feedback, "suggested_sentence", "");
        if (!suggestion.isEmpty()) card.addView(text("Gợi ý: " + suggestion, 13, 0xff77e5c2, false));
    }

    private void addJobActions(LinearLayout card, JsonObject job, String kind,
                               String promptId, String state, int version) {
        if ("failed".equals(state)) {
            TextView retry = text("Thử tạo nhận xét lại", 14, 0xff77e5c2, true);
            retry.setOnClickListener(v -> retry(job)); card.addView(retry);
        }
        if ("ready".equals(state) && "initial".equals(kind) && version == 1
            && findVersion(arrayFromResponse, promptId, 2) == null) {
            TextView revise = text("Sửa câu một lần  →", 14, 0xff77e5c2, true);
            revise.setOnClickListener(v -> openRevision(job,
                findVersion(arrayFromResponse, promptId, 1)));
            card.addView(revise);
        }
    }

    private JsonArray arrayFromResponse;

    private void retry(JsonObject job) {
        String id = value(job, "job_id", "");
        if (id.isEmpty()) return;
        AuthRepository.get(this).retryWritingFeedback(attemptId, id,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) { loadFeedback(); }
                @Override public void failure(String code, String message) { subtitle.setText(message); }
            });
    }

    private void openRevision(JsonObject job, JsonObject original) {
        Intent intent = new Intent(this, WritingRevisionActivity.class);
        intent.putExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID, attemptId);
        intent.putExtra("writing_prompt_id", value(job, "prompt_id", ""));
        intent.putExtra("writing_original", value(original, "text", ""));
        startActivity(intent);
    }

    private JsonObject findVersion(JsonArray versions, String promptId, int version) {
        for (JsonElement element : versions) if (element.isJsonObject()) {
            JsonObject item = element.getAsJsonObject();
            if (promptId.equals(value(item, "prompt_id", "")) && number(item, "version") == version) return item;
        }
        return null;
    }

    private JsonObject firstObject(JsonArray items) {
        for (JsonElement item : items) if (item.isJsonObject()) return item.getAsJsonObject();
        return null;
    }

    private void hideSampleCards() {
        for (int id : new int[]{R.id.original, R.id.grammar, R.id.usage, R.id.natural}) {
            View view = findViewById(id); if (view != null) view.setVisibility(View.GONE);
        }
    }
    private void removeDynamicCards() {
        for (int i = column.getChildCount() - 1; i >= 0; i--) {
            Object tag = column.getChildAt(i).getTag();
            if ("feedback_job".equals(tag)) column.removeViewAt(i);
        }
    }
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this); card.setTag("feedback_job");
        card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackgroundResource(R.drawable.lv_panel);
        return card;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color);
        if (bold) view.setTypeface(null, 1); view.setPadding(0, dp(6), 0, dp(6)); return view;
    }
    private String pendingText(String state) {
        return "ready".equals(state) ? "Không có nhận xét cho trường này." : stateLabel(state);
    }
    private String stateLabel(String state) {
        switch (state == null ? "" : state) {
            case "queued": return "Đang chờ nhận xét";
            case "processing": return "Đang tạo nhận xét";
            case "retryable_error": return "Tạm lỗi · máy chủ sẽ thử lại";
            case "deferred_quota": return "Đang chờ lượt nhận xét tiếp theo";
            case "ready": return "Đã có nhận xét";
            case "failed": return "Không thể tạo nhận xét";
            default: return state;
        }
    }
    private JsonArray array(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }
    private String value(JsonObject object, String key, String fallback) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || value.isJsonNull() || value.getAsString().isEmpty() ? fallback : value.getAsString();
    }
    private int number(JsonObject object, String key) {
        try { return object != null && object.has(key) ? object.get(key).getAsInt() : 0; }
        catch (Exception ignored) { return 0; }
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override protected void onResume() { super.onResume(); if (attemptId != null) loadFeedback(); }
    @Override protected void onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy(); }
}
