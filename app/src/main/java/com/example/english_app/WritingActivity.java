package com.example.english_app;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.english_app.api.AuthRepository;
import com.example.english_app.api.LearningDraftStore;
import com.example.english_app.api.LearningAttemptStore;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

public class WritingActivity extends LearningBaseActivity {
    private static final class PromptInput {
        String id;
        EditText field;
        Runnable pendingSave;
        boolean saveInFlight;
        String queuedValue;
    }

    private final List<PromptInput> prompts = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String contentId, attemptId;
    private JsonObject lesson;
    private TextView warning;
    private TextView submit;
    private boolean submitting;
    private boolean restoringSnapshot;
    private JsonArray submissionAnswers;

    @Override protected int layout() { return R.layout.activity_writing; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        contentId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_CONTENT_ID);
        attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
        String raw = getIntent().getStringExtra(LessonDetailActivity.EXTRA_LESSON_JSON);
        try { lesson = raw == null ? new JsonObject() : JsonParser.parseString(raw).getAsJsonObject(); }
        catch (Exception ignored) { lesson = new JsonObject(); }
        warning = findViewById(R.id.warning);
        submit = findViewById(R.id.submit);
        ((TextView) findViewById(R.id.title)).setText(text(lesson, "title").isEmpty() ? "Luyện viết" : text(lesson, "title"));
        buildPrompts();
        for (int i = 1; i <= 3; i++) {
            int promptId = getResources().getIdentifier("prompt" + i, "id", getPackageName());
            int sentenceId = getResources().getIdentifier("sentence" + i, "id", getPackageName());
            if (promptId != 0) findViewById(promptId).setVisibility(View.GONE);
            if (sentenceId != 0) findViewById(sentenceId).setVisibility(View.GONE);
        }
        if (contentId == null || attemptId == null || prompts.isEmpty()) {
            warning.setText("Thiếu dữ liệu lượt học. Hãy mở bài học lại từ trang chủ.");
            submit.setEnabled(false);
        } else loadAttemptSnapshot();
        submit.setOnClickListener(v -> {
            if (submitting) { submitToServer(); return; }
            for (PromptInput prompt : prompts) if (prompt.field.getText().toString().trim().isEmpty()) {
                warning.setText("Vui lòng viết câu trả lời cho tất cả tình huống."); return;
            }
            submitting = true; submit.setEnabled(false);
            for (PromptInput prompt : prompts) prompt.field.setEnabled(false);
            saveDraftsThenSubmit(0);
        });
    }

    private void buildPrompts() {
        JsonElement value = lesson.get("writing");
        if (value == null || !value.isJsonArray()) return;
        JsonArray rows = value.getAsJsonArray();
        LinearLayout column = findViewById(R.id.contentColumn);
        int insertAt = column.indexOfChild(findViewById(R.id.warning));
        for (int i = 0; i < rows.size(); i++) {
            JsonObject prompt = object(rows.get(i));
            String promptId = text(prompt, "prompt_id");
            if (promptId.isEmpty()) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(16), dp(14), dp(16), dp(14));
            card.setBackgroundResource(R.drawable.lv_panel);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
            cardParams.topMargin = dp(12); column.addView(card, insertAt++, cardParams);
            TextView title = new TextView(this);
            String target = text(prompt, "target_item_id");
            title.setText("Tình huống " + (i + 1) + (target.isEmpty() ? "" : " · " + target));
            title.setTextColor(0xfff4f6ff); title.setTextSize(15); title.setTypeface(null, android.graphics.Typeface.BOLD); card.addView(title);
            TextView body = new TextView(this);
            String context = text(prompt, "context"), instruction = text(prompt, "instruction");
            body.setText((context.isEmpty() ? "" : context + "\n") + instruction);
            body.setTextColor(0xffb8c4e1); body.setTextSize(13); body.setPadding(0, dp(7), 0, dp(5)); card.addView(body);
            EditText field = new EditText(this);
            field.setMinLines(2); field.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
            field.setHint("Viết câu trả lời"); field.setTextColor(0xfff4f6ff); field.setHintTextColor(0xffb8c4e1);
            card.addView(field);
            PromptInput input = new PromptInput(); input.id = promptId; input.field = field; prompts.add(input);
            field.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (restoringSnapshot) return;
                    if (input.pendingSave != null) handler.removeCallbacks(input.pendingSave);
                    String value = s.toString();
                    new LearningDraftStore(WritingActivity.this).save(attemptId, "writing", input.id, value);
                    input.pendingSave = () -> saveDraft(input, value);
                    handler.postDelayed(input.pendingSave, 700L);
                }
                @Override public void afterTextChanged(Editable s) { }
            });
        }
    }

    private void loadAttemptSnapshot() {
        restoreLocalDrafts();
        AuthRepository.get(this).learningAttempt(contentId, attemptId,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    restoringSnapshot = true;
                    JsonElement values = response.get("writing_drafts");
                    if (values != null && values.isJsonArray()) {
                        for (JsonElement element : values.getAsJsonArray()) {
                            JsonObject draft = object(element); String id = text(draft, "item_id");
                            String text = text(object(draft.get("answer")), "text");
                            for (PromptInput input : prompts) if (input.id.equals(id)) input.field.setText(text);
                        }
                    }
                    restoreLocalDrafts();
                    restoringSnapshot = false;
                    syncLocalDrafts();
                }
                @Override public void failure(String code, String message) {
                    syncLocalDrafts();
                    if (!isFinishing()) warning.setText("Đang khôi phục bản nháp trên thiết bị.");
                }
            });
    }

    private void restoreLocalDrafts() {
        boolean wasRestoring = restoringSnapshot;
        restoringSnapshot = true;
        LearningDraftStore localDrafts = new LearningDraftStore(this);
        for (PromptInput input : prompts) {
            String local = localDrafts.read(attemptId, "writing", input.id);
            if (local != null) input.field.setText(local);
        }
        restoringSnapshot = wasRestoring;
    }

    private void scheduleDraftSave(PromptInput input, String value) {
        if (input.pendingSave != null) handler.removeCallbacks(input.pendingSave);
        input.pendingSave = () -> saveDraft(input, value);
        handler.postDelayed(input.pendingSave, 700L);
    }

    private void syncLocalDrafts() {
        LearningDraftStore localDrafts = new LearningDraftStore(this);
        for (PromptInput input : prompts) {
            String local = localDrafts.read(attemptId, "writing", input.id);
            if (local != null) scheduleDraftSave(input, local);
        }
    }

    private void saveDraft(PromptInput prompt, String value) {
        if (contentId == null || attemptId == null || isFinishing()) return;
        if (prompt.saveInFlight) { prompt.queuedValue = value; return; }
        prompt.saveInFlight = true;
        AuthRepository.get(this).saveWritingDraft(contentId, attemptId, prompt.id, value,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    new LearningDraftStore(WritingActivity.this).clearIfMatches(attemptId, "writing", prompt.id, value);
                    finishDraftSave(prompt, value, true);
                }
                @Override public void failure(String code, String message) {
                    finishDraftSave(prompt, value, false);
                }
            });
    }

    private void finishDraftSave(PromptInput prompt, String sentValue, boolean success) {
        prompt.saveInFlight = false;
        if (isFinishing()) return;
        String latest = new LearningDraftStore(this).read(attemptId, "writing", prompt.id);
        String queued = prompt.queuedValue;
        prompt.queuedValue = null;
        if (queued != null && !queued.equals(sentValue)) saveDraft(prompt, queued);
        else if (!success) warning.setText("Đang giữ bản nháp trên thiết bị để đồng bộ lại.");
        else if (latest == null) warning.setText("Đã đồng bộ bản nháp.");
        else if (!latest.equals(sentValue)) saveDraft(prompt, latest);
    }

    private void saveDraftsThenSubmit(int index) {
        if (index >= prompts.size()) { submitToServer(); return; }
        PromptInput prompt = prompts.get(index);
        if (prompt.pendingSave != null) { handler.removeCallbacks(prompt.pendingSave); prompt.pendingSave = null; }
        String value = prompt.field.getText().toString().trim();
        AuthRepository.get(this).saveWritingDraft(contentId, attemptId, prompt.id, value,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) { saveDraftsThenSubmit(index + 1); }
                @Override public void failure(String code, String message) {
                    submit.setEnabled(true);
                    if ("VALIDATION_ERROR".equals(code)) {
                        submitting = false;
                        for (PromptInput input : prompts) input.field.setEnabled(true);
                        submit.setText("Nộp lại bài viết");
                    } else submit.setText("Gửi lại cùng nội dung");
                    warning.setText(message);
                }
            });
    }

    private void submitToServer() {
        if (submissionAnswers == null) {
            submissionAnswers = new JsonArray();
            for (PromptInput prompt : prompts) {
                JsonObject answer = new JsonObject(); answer.addProperty("prompt_id", prompt.id);
                answer.addProperty("text", prompt.field.getText().toString().trim()); submissionAnswers.add(answer);
            }
        }
        LearningAttemptStore store = new LearningAttemptStore(this);
        String key = store.getOrCreateSubmissionKey(attemptId, "writing");
        AuthRepository.get(this).submitWriting(contentId, attemptId, key, submissionAnswers,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    store.clearSubmissionKey(attemptId, "writing");
                    new LearningDraftStore(WritingActivity.this).clearKind(attemptId, "writing");
                    android.content.Intent intent = flowIntent(LessonCompleteActivity.class);
                    intent.putExtra(LessonCompleteActivity.EXTRA_RESULT_JSON, response.toString());
                    startActivity(intent); finish();
                }
                @Override public void failure(String code, String message) {
                    submit.setEnabled(true);
                    if ("VALIDATION_ERROR".equals(code)) {
                        store.clearSubmissionKey(attemptId, "writing");
                        submissionAnswers = null;
                        submitting = false;
                        for (PromptInput input : prompts) input.field.setEnabled(true);
                        submit.setText("Nộp lại bài viết");
                    } else {
                        submitting = true;
                        submit.setText("Gửi lại cùng nội dung");
                    }
                    warning.setText(message == null ? "Không nộp được bài viết." : message);
                }
            });
    }

    private android.content.Intent flowIntent(Class<?> target) {
        android.content.Intent intent = new android.content.Intent(this, target);
        intent.putExtra(LessonDetailActivity.EXTRA_CONTENT_ID, contentId);
        intent.putExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID, attemptId);
        intent.putExtra(LessonDetailActivity.EXTRA_LESSON_JSON, lesson.toString());
        String topic = getIntent().getStringExtra(LearningProgress.EXTRA_TOPIC_ID);
        if (topic != null) intent.putExtra(LearningProgress.EXTRA_TOPIC_ID, topic);
        return intent;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private JsonObject object(JsonElement value) { return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject(); }
    private String text(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }
    @Override protected void onDestroy() {
        for (PromptInput input : prompts) if (input.pendingSave != null) handler.removeCallbacks(input.pendingSave);
        super.onDestroy();
    }
}
