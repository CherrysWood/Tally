package com.example.budgetapp.ui;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.budgetapp.R;
import com.example.budgetapp.database.AppDatabase;
import com.example.budgetapp.database.AssetAccount;
import com.example.budgetapp.miuix.MiuixViewStyler;
import com.example.budgetapp.util.AssetSpinnerAdapter;
import com.example.budgetapp.util.AssistantConfig;
import com.example.budgetapp.util.CategoryManager;
import com.example.budgetapp.util.CurrencyUtils;
import com.example.budgetapp.util.HapticUtils;
import com.example.budgetapp.util.TagManager;
import com.google.android.accessibility.selecttospeak.SelectToSpeakService;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 透明弹窗 Activity：承载自动记账确认卡片。
 * 使用 Activity 承接系统返回手势，确保输入法弹出时第一次返回先收起输入法，
 * 输入法收起后再次返回才最小化到屏幕底部边缘小把手。
 */
public class AutoTrackConfirmActivity extends AppCompatActivity {

    private static final int MAX_TAGS_PER_TX = 5;
    private static final List<String> PRESET_TAG_CANDIDATES = Arrays.asList(
            "淘宝闪购", "美团外卖", "饿了么", "淘宝", "京东", "拼多多", "抖音", "日常", "聚餐", "出行", "网购"
    );

    private final List<AssetAccount> loadedAssets = new ArrayList<>();
    private final List<AssetAccount> transferAssets = new ArrayList<>();
    private final List<String> selectedTags = new ArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private EditText etAmount;
    private Button btnCurrency;
    private RadioGroup rgType;
    private EditText etCategory;
    private EditText etTarget;
    private EditText etNote;
    private EditText etRemark;
    private TextView tvTagToggle;
    private HorizontalScrollView hsvTags;
    private LinearLayout llTags;
    private boolean showTagBar = false;
    private boolean isSaving = false;
    private TextView tvTimePicker;
    private View cardCategory;
    private View layoutLedgerAssetRow;
    private View layoutTransfer;
    private Spinner spTransferFrom;
    private Spinner spTransferTo;
    private TextView btnTransferSwap;
    private EditText etTransferFee;
    private Spinner spAsset;
    private Button btnViewPhoto;

    private String selectedCategory = "";
    private String selectedSubCategory = null;
    private long selectedTimeMillis = 0L;
    private boolean isExcludedFromBudget = false;
    private boolean isCurrencyEnabled = false;
    private AssistantConfig config;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AutoTrackConfirmState state = AutoTrackConfirmState.getInstance();
        if (!state.active) {
            finish();
            overridePendingTransition(0, 0);
            return;
        }

        SelectToSpeakService.dismissMinimizedHandle();
        setContentView(R.layout.window_confirm_transaction);

        FrameLayout rootView = findViewById(R.id.window_root);
        View cardContent = findViewById(R.id.window_card_content);
        if (rootView != null) {
            rootView.setBackgroundColor(Color.parseColor("#80000000"));
            ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
                Insets sysBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
                Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
                int bottom = Math.max(sysBars.bottom, ime.bottom);
                v.setPadding(sysBars.left, sysBars.top, sysBars.right, bottom);
                return windowInsets;
            });
            rootView.setOnClickListener(v -> {
                if (isImeVisible(rootView)) {
                    hideIme(rootView);
                } else {
                    minimizeToBottomHandle();
                }
            });
        }
        View cardInner = findViewById(R.id.window_card_inner);
        if (cardContent != null) {
            ViewGroup.LayoutParams cardLp = cardContent.getLayoutParams();
            if (cardLp != null) {
                cardLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                cardContent.setLayoutParams(cardLp);
            }
            cardContent.setOnClickListener(v -> {});
        }
        if (cardInner != null) {
            ViewGroup.LayoutParams innerLp = cardInner.getLayoutParams();
            if (innerLp != null) {
                innerLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                cardInner.setLayoutParams(innerLp);
            }
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                minimizeToBottomHandle();
            }
        });

        bindViewsAndInit(rootView, state);
    }

    private boolean isImeVisible(View rootView) {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(rootView);
        return insets != null && insets.isVisible(WindowInsetsCompat.Type.ime());
    }

    private void hideIme(View rootView) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(rootView.getWindowToken(), 0);
        }
    }

    private void bindViewsAndInit(FrameLayout rootView, AutoTrackConfirmState state) {
        SharedPreferences prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
        isCurrencyEnabled = prefs.getBoolean("enable_currency", false);
        boolean isPhotoBackupEnabled = prefs.getBoolean("enable_photo_backup", false);
        boolean isBudgetFeatureEnabled = prefs.getBoolean("is_budget_enabled", false);
        config = new AssistantConfig(this);

        etAmount = findViewById(R.id.et_window_amount);
        btnCurrency = findViewById(R.id.btn_window_currency);
        rgType = findViewById(R.id.rg_window_type);
        RecyclerView rvCategory = findViewById(R.id.rv_window_category);
        TextView tvCategoryLabel = findViewById(R.id.tv_window_category_label);
        etCategory = findViewById(R.id.et_window_category);
        etTarget = findViewById(R.id.et_window_target);
        etNote = null;
        etRemark = findViewById(R.id.et_window_remark);
        tvTagToggle = findViewById(R.id.tv_window_tag_toggle);
        hsvTags = findViewById(R.id.hsv_window_tags);
        llTags = findViewById(R.id.ll_window_tags);
        tvTimePicker = findViewById(R.id.tv_window_time_picker);
        cardCategory = findViewById(R.id.card_window_category);
        layoutLedgerAssetRow = findViewById(R.id.layout_ledger_asset_row);
        layoutTransfer = findViewById(R.id.layout_window_transfer);
        spTransferFrom = findViewById(R.id.sp_window_transfer_from);
        spTransferTo = findViewById(R.id.sp_window_transfer_to);
        btnTransferSwap = findViewById(R.id.btn_window_transfer_swap);
        etTransferFee = findViewById(R.id.et_window_transfer_fee);
        spAsset = findViewById(R.id.sp_asset);
        Button btnSave = findViewById(R.id.btn_window_save);
        Button btnCancel = findViewById(R.id.btn_window_cancel);
        Button btnTakePhoto = findViewById(R.id.btn_window_take_photo);
        btnViewPhoto = findViewById(R.id.btn_window_view_photo);
        ImageView ivExcludeBudget = findViewById(R.id.iv_window_exclude_budget);

        isExcludedFromBudget = state.excludeFromBudget;
        if (isBudgetFeatureEnabled && ivExcludeBudget != null) {
            ivExcludeBudget.setVisibility(View.VISIBLE);
            Runnable updateDotUi = () -> {
                if (isExcludedFromBudget) {
                    ivExcludeBudget.setColorFilter(ContextCompat.getColor(this, R.color.app_blue));
                    ivExcludeBudget.setImageResource(R.drawable.ic_dot_filled);
                } else {
                    ivExcludeBudget.setColorFilter(Color.parseColor("#888888"));
                    ivExcludeBudget.setImageResource(R.drawable.ic_dot_outline);
                }
            };
            updateDotUi.run();
            ivExcludeBudget.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
                isExcludedFromBudget = !isExcludedFromBudget;
                updateDotUi.run();
                Toast.makeText(this, isExcludedFromBudget ? "该笔账单将不计入预算" : "该笔账单正常计入预算", Toast.LENGTH_SHORT).show();
            });
        } else if (ivExcludeBudget != null) {
            ivExcludeBudget.setVisibility(View.GONE);
        }

        selectedTimeMillis = state.transactionTime > 0L ? state.transactionTime : System.currentTimeMillis();
        etAmount.setText(state.amountText);
        if (etNote != null) etNote.setText(state.note);
        etRemark.setText(state.remark);
        etTarget.setText(state.targetObject);
        if (etTransferFee != null) etTransferFee.setText(state.transferFeeText);

        if (tvTimePicker != null) {
            tvTimePicker.setText(com.example.budgetapp.miuix.MiuixQuickOverlayController.formatNoteTimestamp(selectedTimeMillis));
            tvTimePicker.setOnClickListener(v -> showDateTimePicker());
        }

        selectedTags.clear();
        selectedTags.addAll(state.selectedTags);
        if (tvTagToggle != null) {
            float d = getResources().getDisplayMetrics().density;
            ViewGroup.LayoutParams tlp = tvTagToggle.getLayoutParams();
            if (tlp != null) {
                tlp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                tvTagToggle.setLayoutParams(tlp);
            }
            tvTagToggle.setMinWidth((int) (28 * d + 0.5f));
            int padH = (int) (8 * d + 0.5f);
            tvTagToggle.setPadding(padH, 0, padH, 0);
            tvTagToggle.setOnClickListener(v -> {
                HapticUtils.tap(v, HapticUtils.Scope.TAB_FILTER);
                showTagBar = !showTagBar;
                renderTagBar();
            });
        }
        renderTagBar();

        if (isCurrencyEnabled) {
            btnCurrency.setVisibility(View.VISIBLE);
            btnCurrency.setText(state.currencySymbol);
            btnCurrency.setOnClickListener(v -> CurrencyUtils.showCurrencyDialog(this, btnCurrency, true));
        } else {
            btnCurrency.setVisibility(View.GONE);
        }

        if (isPhotoBackupEnabled) {
            btnTakePhoto.setVisibility(View.VISIBLE);
            if (state.photoPath != null && !state.photoPath.isEmpty()) {
                btnViewPhoto.setVisibility(View.VISIBLE);
            }
            btnTakePhoto.setOnClickListener(v -> showLocalPhotoDialog(rootView, actionType -> startPhotoAction(actionType, null)));
            btnViewPhoto.setOnClickListener(v -> {
                if (state.photoPath != null) {
                    startPhotoAction(PhotoActionActivity.ACTION_VIEW, state.photoPath);
                }
            });
        }

        List<String> expenseCategories = CategoryManager.getExpenseCategories(this);
        List<String> incomeCategories = CategoryManager.getIncomeCategories(this);

        rvCategory.setLayoutManager(new GridLayoutManager(this, 4));

        selectedCategory = state.category;
        selectedSubCategory = state.subCategory;
        List<String> currentList = (state.type == 1) ? incomeCategories : expenseCategories;

        if (state.type == 0 || state.type == 1) {
            if (!currentList.contains(selectedCategory)) {
                if (state.type == 0 && (selectedCategory.equals("微信") || selectedCategory.equals("支付宝")
                        || selectedCategory.equals("淘宝") || selectedCategory.equals("京东") || selectedCategory.equals("拼多多"))) {
                    selectedCategory = "购物";
                } else if (state.type == 0 && selectedCategory.equals("美团")) {
                    selectedCategory = "餐饮";
                } else {
                    String customText = !state.customCategory.isEmpty() ? state.customCategory : selectedCategory;
                    selectedCategory = "自定义";
                    etCategory.setText(customText);
                    etCategory.setVisibility(View.VISIBLE);
                }
            } else if ("自定义".equals(selectedCategory)) {
                etCategory.setText(state.customCategory);
                etCategory.setVisibility(View.VISIBLE);
            }
        }

        CategoryAdapter categoryAdapter = new CategoryAdapter(this, currentList, selectedCategory, cat -> {
            selectedCategory = cat;
            selectedSubCategory = null;
            etCategory.setVisibility("自定义".equals(cat) ? View.VISIBLE : View.GONE);
        });
        categoryAdapter.setEditorPillMode(true);

        categoryAdapter.setOnCategoryLongClickListener(cat -> {
            if (CategoryManager.isSubCategoryEnabled(this) && !"自定义".equals(cat)) {
                if (!cat.equals(selectedCategory)) {
                    categoryAdapter.setSelectedCategory(cat);
                    selectedCategory = cat;
                    selectedSubCategory = null;
                    etCategory.setVisibility(View.GONE);
                }
                showSubCategoryDialog(cat, categoryAdapter);
                return true;
            }
            return false;
        });
        rvCategory.setAdapter(categoryAdapter);
        rvCategory.setNestedScrollingEnabled(false);

        if (state.type == 2) {
            rgType.check(R.id.rb_window_transfer);
            if (cardCategory != null) cardCategory.setVisibility(View.GONE);
            if (layoutLedgerAssetRow != null) layoutLedgerAssetRow.setVisibility(View.GONE);
            if (layoutTransfer != null) layoutTransfer.setVisibility(View.VISIBLE);
            selectedCategory = "资产互转";
            selectedSubCategory = null;
        } else if (state.type == 1) {
            rgType.check(R.id.rb_window_income);
        } else if (state.type == 3) {
            rgType.check(R.id.rb_window_liability);
            if (tvCategoryLabel != null) tvCategoryLabel.setText("负债对象");
            rvCategory.setVisibility(View.GONE);
            etCategory.setVisibility(View.GONE);
            etTarget.setVisibility(View.VISIBLE);
            etTarget.setHint("输入负债对象*");
        } else if (state.type == 4) {
            rgType.check(R.id.rb_window_loan);
            if (tvCategoryLabel != null) tvCategoryLabel.setText("借出对象");
            rvCategory.setVisibility(View.GONE);
            etCategory.setVisibility(View.GONE);
            etTarget.setVisibility(View.VISIBLE);
            etTarget.setHint("输入借出对象*");
        } else {
            rgType.check(R.id.rb_window_expense);
        }

        rgType.setOnCheckedChangeListener((group, checkedId) -> {
            boolean isTransfer = (checkedId == R.id.rb_window_transfer);
            if (cardCategory != null) cardCategory.setVisibility(isTransfer ? View.GONE : View.VISIBLE);
            if (layoutLedgerAssetRow != null) layoutLedgerAssetRow.setVisibility(isTransfer ? View.GONE : View.VISIBLE);
            if (layoutTransfer != null) layoutTransfer.setVisibility(isTransfer ? View.VISIBLE : View.GONE);
            if (isTransfer) {
                selectedCategory = "资产互转";
                selectedSubCategory = null;
                return;
            }
            if (checkedId == R.id.rb_window_income) {
                if (tvCategoryLabel != null) tvCategoryLabel.setText("分类（长按选二级分类）");
                rvCategory.setVisibility(View.VISIBLE);
                etTarget.setVisibility(View.GONE);
                categoryAdapter.updateData(incomeCategories);
                String first = incomeCategories.isEmpty() ? "自定义" : incomeCategories.get(0);
                categoryAdapter.setSelectedCategory(first);
                selectedCategory = first;
                selectedSubCategory = null;
                etCategory.setVisibility("自定义".equals(first) ? View.VISIBLE : View.GONE);
            } else if (checkedId == R.id.rb_window_expense) {
                if (tvCategoryLabel != null) tvCategoryLabel.setText("分类（长按选二级分类）");
                rvCategory.setVisibility(View.VISIBLE);
                etTarget.setVisibility(View.GONE);
                categoryAdapter.updateData(expenseCategories);
                String first = expenseCategories.isEmpty() ? "自定义" : expenseCategories.get(0);
                categoryAdapter.setSelectedCategory(first);
                selectedCategory = first;
                selectedSubCategory = null;
                etCategory.setVisibility("自定义".equals(first) ? View.VISIBLE : View.GONE);
            } else if (checkedId == R.id.rb_window_liability) {
                if (tvCategoryLabel != null) tvCategoryLabel.setText("负债对象");
                rvCategory.setVisibility(View.GONE);
                etCategory.setVisibility(View.GONE);
                etTarget.setVisibility(View.VISIBLE);
                etTarget.setHint("输入负债对象*");
                selectedCategory = "借入";
            } else if (checkedId == R.id.rb_window_loan) {
                if (tvCategoryLabel != null) tvCategoryLabel.setText("借出对象");
                rvCategory.setVisibility(View.GONE);
                etCategory.setVisibility(View.GONE);
                etTarget.setVisibility(View.VISIBLE);
                etTarget.setHint("输入借出对象*");
                selectedCategory = "借出";
            }
        });

        final AssetSpinnerAdapter transferFromAdapter = spTransferFrom != null ? new AssetSpinnerAdapter(this) : null;
        final AssetSpinnerAdapter transferToAdapter = spTransferTo != null ? new AssetSpinnerAdapter(this) : null;
        if (spTransferFrom != null && transferFromAdapter != null) {
            spTransferFrom.setAdapter(transferFromAdapter);
            AssetSpinnerAdapter.limitDropDownHeight(spTransferFrom);
        }
        if (spTransferTo != null && transferToAdapter != null) {
            spTransferTo.setAdapter(transferToAdapter);
            AssetSpinnerAdapter.limitDropDownHeight(spTransferTo);
        }
        if (btnTransferSwap != null && spTransferFrom != null && spTransferTo != null) {
            btnTransferSwap.setOnClickListener(v -> {
                com.example.budgetapp.util.HapticUtils.tap(v);
                int f = spTransferFrom.getSelectedItemPosition();
                int t = spTransferTo.getSelectedItemPosition();
                if (f >= 0 && t >= 0) {
                    spTransferFrom.setSelection(t);
                    spTransferTo.setSelection(f);
                }
            });
        }

        final AssetSpinnerAdapter adapter = config.isAssetsEnabled() ? new AssetSpinnerAdapter(this) : null;
        if (adapter != null) {
            spAsset.setVisibility(View.VISIBLE);
            spAsset.setAdapter(adapter);
            AssetSpinnerAdapter.limitDropDownHeight(spAsset);
        } else {
            spAsset.setVisibility(View.GONE);
        }

        AppDatabase.databaseWriteExecutor.execute(() -> {
            List<AssetAccount> assets = AppDatabase.getDatabase(this).assetAccountDao().getAssetsByTypeSync(0);
            List<AssetAccount> liabilities = AppDatabase.getDatabase(this).assetAccountDao().getAssetsByTypeSync(1);

            loadedAssets.clear();
            AssetAccount noAsset = new AssetAccount("不关联资产", 0, 0);
            noAsset.id = 0;
            loadedAssets.add(noAsset);
            transferAssets.clear();
            if (assets != null) {
                loadedAssets.addAll(assets);
                transferAssets.addAll(assets);
            }
            if (liabilities != null) {
                loadedAssets.addAll(liabilities);
                transferAssets.addAll(liabilities);
            }

            int targetAssetId = (state.selectedAssetId >= 0)
                    ? state.selectedAssetId
                    : ((state.matchedAssetId > 0) ? state.matchedAssetId : config.getDefaultAssetId());
            int initTransferToId = state.transferTargetAssetId;

            mainHandler.post(() -> {
                if (adapter != null) {
                    adapter.clear();
                    adapter.addAll(loadedAssets);
                    adapter.notifyDataSetChanged();
                    for (int i = 0; i < loadedAssets.size(); i++) {
                        if (loadedAssets.get(i).id == targetAssetId) {
                            spAsset.setSelection(i);
                            break;
                        }
                    }
                }
                if (transferFromAdapter != null && transferToAdapter != null) {
                    transferFromAdapter.clear();
                    transferFromAdapter.addAll(transferAssets);
                    transferFromAdapter.notifyDataSetChanged();
                    transferToAdapter.clear();
                    transferToAdapter.addAll(transferAssets);
                    transferToAdapter.notifyDataSetChanged();
                    if (!transferAssets.isEmpty()) {
                        int fIdx = 0;
                        for (int i = 0; i < transferAssets.size(); i++) {
                            if (transferAssets.get(i).id == targetAssetId) {
                                fIdx = i;
                                break;
                            }
                        }
                        int tIdx = transferAssets.size() > 1 ? (fIdx == 0 ? 1 : 0) : 0;
                        if (initTransferToId > 0) {
                            for (int i = 0; i < transferAssets.size(); i++) {
                                if (transferAssets.get(i).id == initTransferToId) {
                                    tIdx = i;
                                    break;
                                }
                            }
                        }
                        spTransferFrom.setSelection(fIdx);
                        spTransferTo.setSelection(tIdx);
                    }
                }
            });
        });

        btnSave.setOnClickListener(v -> {
            if (isSaving) return;
            try {
                double finalAmountValue = Double.parseDouble(etAmount.getText().toString());
                String finalNoteText = com.example.budgetapp.miuix.MiuixQuickOverlayController.formatNoteTimestamp(selectedTimeMillis);
                String finalRemarkText = etRemark.getText().toString().trim();

                int checkedId = rgType.getCheckedRadioButtonId();
                int finalTypeInt = 0;
                if (checkedId == R.id.rb_window_income) finalTypeInt = 1;
                else if (checkedId == R.id.rb_window_transfer) finalTypeInt = 2;
                else if (checkedId == R.id.rb_window_liability) finalTypeInt = 3;
                else if (checkedId == R.id.rb_window_loan) finalTypeInt = 4;

                String finalCatName = selectedCategory;
                String targetObject = null;
                int liabilityLoanType = -1;
                int assetIdInt = 0;

                if (finalTypeInt == 2) {
                    finalCatName = "资产互转";
                    if (transferAssets.size() < 2) {
                        Toast.makeText(this, "请先在资产页添加至少两个账户", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int fPos = spTransferFrom != null ? spTransferFrom.getSelectedItemPosition() : -1;
                    int tPos = spTransferTo != null ? spTransferTo.getSelectedItemPosition() : -1;
                    if (fPos < 0 || fPos >= transferAssets.size() || tPos < 0 || tPos >= transferAssets.size()) {
                        Toast.makeText(this, "请选择转出和转入账户", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    AssetAccount fromAcc = transferAssets.get(fPos);
                    AssetAccount toAcc = transferAssets.get(tPos);
                    if (fromAcc.id == toAcc.id) {
                        Toast.makeText(this, "转出和转入账户不能相同", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    assetIdInt = fromAcc.id;
                    double fee = 0.0;
                    if (etTransferFee != null) {
                        String feeStr = etTransferFee.getText().toString().trim();
                        if (!feeStr.isEmpty()) {
                            fee = Math.max(0.0, Double.parseDouble(feeStr));
                        }
                    }
                    SelectToSpeakService.setPendingTransfer(toAcc.id, fee);
                    if (finalRemarkText.isEmpty()) {
                        finalRemarkText = fromAcc.name + " → " + toAcc.name;
                    }
                } else if (checkedId == R.id.rb_window_liability) {
                    targetObject = etTarget.getText().toString().trim();
                    if (targetObject.isEmpty()) {
                        Toast.makeText(this, "请输入负债对象", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    liabilityLoanType = 1;
                } else if (checkedId == R.id.rb_window_loan) {
                    targetObject = etTarget.getText().toString().trim();
                    if (targetObject.isEmpty()) {
                        Toast.makeText(this, "请输入借出对象", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    liabilityLoanType = 2;
                } else if ("自定义".equals(finalCatName)) {
                    String customInput = etCategory.getText().toString().trim();
                    finalCatName = !customInput.isEmpty() ? customInput : (finalTypeInt == 1 ? "退款" : "其他");
                }

                if (finalTypeInt != 2 && config.isAssetsEnabled() && spAsset.getSelectedItemPosition() >= 0
                        && spAsset.getSelectedItemPosition() < loadedAssets.size()) {
                    assetIdInt = loadedAssets.get(spAsset.getSelectedItemPosition()).id;
                }

                String finalSymbol = isCurrencyEnabled ? btnCurrency.getText().toString() : "¥";
                List<String> mergedTags = TagManager.mergeTagsWithRemark(selectedTags, finalRemarkText);
                SelectToSpeakService.setPendingTags(TagManager.encodeTags(mergedTags));

                isSaving = true;
                btnSave.setEnabled(false);
                SelectToSpeakService.saveTransactionToDatabase(
                        getApplicationContext(),
                        finalAmountValue,
                        finalTypeInt,
                        finalCatName,
                        selectedSubCategory,
                        finalNoteText,
                        finalRemarkText,
                        assetIdInt,
                        finalSymbol,
                        state.photoPath,
                        selectedTimeMillis,
                        targetObject,
                        liabilityLoanType,
                        isExcludedFromBudget
                );
                SelectToSpeakService.dismissAutoTrackSession();
                finish();
                overridePendingTransition(0, 0);
            } catch (Exception e) {
                Toast.makeText(this, "金额错误", Toast.LENGTH_SHORT).show();
            }
        });

        btnCancel.setOnClickListener(v -> {
            SelectToSpeakService.dismissAutoTrackSession();
            finish();
            overridePendingTransition(0, 0);
        });
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void renderTagBar() {
        MiuixViewStyler.Palette palette = MiuixViewStyler.resolvePalette(this);
        int primaryColor = palette.getPrimary();
        int textPrimary = palette.getOnSurface();
        int textSecondary = palette.getOnSurfaceVariantSummary();
        boolean isDark = palette.isDark();

        boolean toggleActive = showTagBar || !selectedTags.isEmpty();
        if (tvTagToggle != null) {
            tvTagToggle.setText(selectedTags.isEmpty() ? "#" : ("# " + selectedTags.size()));
            tvTagToggle.setTextColor(toggleActive ? primaryColor : textSecondary);
            GradientDrawable toggleBg = new GradientDrawable();
            toggleBg.setShape(GradientDrawable.RECTANGLE);
            toggleBg.setCornerRadius(dp(9));
            toggleBg.setColor(toggleActive
                    ? ColorUtils.setAlphaComponent(primaryColor, 36)
                    : ColorUtils.setAlphaComponent(textPrimary, isDark ? 22 : 14));
            tvTagToggle.setBackground(toggleBg);
        }

        if (hsvTags == null || llTags == null) return;
        boolean visible = showTagBar || !selectedTags.isEmpty();
        hsvTags.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible) return;

        llTags.removeAllViews();
        for (String tag : new ArrayList<>(selectedTags)) {
            TextView chip = new TextView(this);
            chip.setText("#" + tag + " ×");
            chip.setTextSize(11.5f);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            chip.setTextColor(primaryColor);
            chip.setPadding(dp(9), dp(4), dp(9), dp(4));
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(dp(8));
            bg.setColor(ColorUtils.setAlphaComponent(primaryColor, 36));
            chip.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(6));
            chip.setOnClickListener(v -> {
                HapticUtils.tap(v, HapticUtils.Scope.TAB_FILTER);
                selectedTags.remove(tag);
                renderTagBar();
            });
            llTags.addView(chip, lp);
        }

        if (showTagBar) {
            Set<String> candidates = new LinkedHashSet<>();
            List<String> recent = TagManager.getRecentTags(this);
            if (recent != null) candidates.addAll(recent);
            candidates.addAll(PRESET_TAG_CANDIDATES);

            int added = 0;
            for (String tag : candidates) {
                if (selectedTags.contains(tag)) continue;
                if (added >= 12) break;
                TextView chip = new TextView(this);
                chip.setText("#" + tag);
                chip.setTextSize(11.5f);
                chip.setTextColor(textSecondary);
                chip.setPadding(dp(9), dp(4), dp(9), dp(4));
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(dp(8));
                bg.setColor(ColorUtils.setAlphaComponent(textPrimary, isDark ? 22 : 14));
                chip.setBackground(bg);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMarginEnd(dp(6));
                chip.setOnClickListener(v -> {
                    if (selectedTags.size() >= MAX_TAGS_PER_TX) {
                        Toast.makeText(this, "单笔最多添加 5 个标签", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    HapticUtils.tap(v, HapticUtils.Scope.TAB_FILTER);
                    selectedTags.add(tag);
                    renderTagBar();
                });
                llTags.addView(chip, lp);
                added++;
            }

            TextView addChip = new TextView(this);
            addChip.setText("+ 新建标签");
            addChip.setTextSize(11.5f);
            addChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            addChip.setTextColor(primaryColor);
            addChip.setPadding(dp(9), dp(4), dp(9), dp(4));
            GradientDrawable addBg = new GradientDrawable();
            addBg.setShape(GradientDrawable.RECTANGLE);
            addBg.setCornerRadius(dp(8));
            addBg.setColor(ColorUtils.setAlphaComponent(primaryColor, 24));
            addChip.setBackground(addBg);
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            addChip.setOnClickListener(v -> showNewTagDialog());
            llTags.addView(addChip, addLp);
        }
    }

    private void showNewTagDialog() {
        EditText input = new EditText(this);
        input.setHint("如：淘宝闪购、差旅");
        input.setSingleLine(true);
        int pad = dp(20);
        FrameLayout container = new FrameLayout(this);
        container.setPadding(pad, dp(8), pad, 0);
        container.addView(input, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle("新建标签")
                .setView(container)
                .setPositiveButton("添加", (d, w) -> {
                    String norm = TagManager.normalizeTag(input.getText().toString());
                    if (norm.isEmpty()) return;
                    if (!selectedTags.contains(norm)) {
                        if (selectedTags.size() >= MAX_TAGS_PER_TX) {
                            Toast.makeText(this, "单笔最多添加 5 个标签", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        selectedTags.add(norm);
                        renderTagBar();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showDateTimePicker() {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(selectedTimeMillis > 0L ? selectedTimeMillis : System.currentTimeMillis());
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH);
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        new DatePickerDialog(this, (view, y, m, d) -> {
            new TimePickerDialog(this, (timeView, h, min) -> {
                Calendar picked = Calendar.getInstance();
                picked.set(Calendar.YEAR, y);
                picked.set(Calendar.MONTH, m);
                picked.set(Calendar.DAY_OF_MONTH, d);
                picked.set(Calendar.HOUR_OF_DAY, h);
                picked.set(Calendar.MINUTE, min);
                picked.set(Calendar.SECOND, 0);
                picked.set(Calendar.MILLISECOND, 0);
                selectedTimeMillis = picked.getTimeInMillis();
                if (tvTimePicker != null) {
                    tvTimePicker.setText(com.example.budgetapp.miuix.MiuixQuickOverlayController.formatNoteTimestamp(selectedTimeMillis));
                }
            }, hour, minute, true).show();
        }, year, month, day).show();
    }

    private void minimizeToBottomHandle() {
        AutoTrackConfirmState state = AutoTrackConfirmState.getInstance();
        if (etAmount != null) state.amountText = etAmount.getText().toString();
        if (etNote != null) state.note = etNote.getText().toString();
        if (etRemark != null) state.remark = etRemark.getText().toString();
        if (etCategory != null) state.customCategory = etCategory.getText().toString();
        if (etTarget != null) state.targetObject = etTarget.getText().toString();
        if (etTransferFee != null) state.transferFeeText = etTransferFee.getText().toString();
        state.transactionTime = selectedTimeMillis;
        if (btnCurrency != null && isCurrencyEnabled) {
            state.currencySymbol = btnCurrency.getText().toString();
        }
        int checkedId = rgType != null ? rgType.getCheckedRadioButtonId() : -1;
        if (checkedId == R.id.rb_window_income) state.type = 1;
        else if (checkedId == R.id.rb_window_transfer) state.type = 2;
        else if (checkedId == R.id.rb_window_liability) state.type = 3;
        else if (checkedId == R.id.rb_window_loan) state.type = 4;
        else state.type = 0;

        if (state.type == 2) {
            if (spTransferFrom != null && spTransferFrom.getSelectedItemPosition() >= 0
                    && spTransferFrom.getSelectedItemPosition() < transferAssets.size()) {
                state.selectedAssetId = transferAssets.get(spTransferFrom.getSelectedItemPosition()).id;
            }
            if (spTransferTo != null && spTransferTo.getSelectedItemPosition() >= 0
                    && spTransferTo.getSelectedItemPosition() < transferAssets.size()) {
                state.transferTargetAssetId = transferAssets.get(spTransferTo.getSelectedItemPosition()).id;
            }
        } else if (spAsset != null && config != null && config.isAssetsEnabled()
                && spAsset.getSelectedItemPosition() >= 0
                && spAsset.getSelectedItemPosition() < loadedAssets.size()) {
            state.selectedAssetId = loadedAssets.get(spAsset.getSelectedItemPosition()).id;
        }
        state.category = selectedCategory;
        state.subCategory = selectedSubCategory;
        state.selectedTags.clear();
        state.selectedTags.addAll(selectedTags);
        state.excludeFromBudget = isExcludedFromBudget;

        SelectToSpeakService.showMinimizedHandle(getApplicationContext());
        finish();
        overridePendingTransition(0, 0);
    }

    private void showLocalPhotoDialog(FrameLayout root, java.util.function.IntConsumer listener) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_photo_action, root, false);
        View mask = new View(this);
        mask.setBackgroundColor(Color.parseColor("#80000000"));
        mask.setOnClickListener(v -> {
            root.removeView(mask);
            root.removeView(dialogView);
        });
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        root.addView(mask, params);
        android.view.ViewGroup.LayoutParams lp = dialogView.getLayoutParams();
        FrameLayout.LayoutParams dialogParams = new FrameLayout.LayoutParams(lp.width, lp.height);
        dialogParams.gravity = Gravity.CENTER;
        root.addView(dialogView, dialogParams);

        dialogView.findViewById(R.id.btn_action_camera).setOnClickListener(v -> {
            root.removeView(mask);
            root.removeView(dialogView);
            listener.accept(PhotoActionActivity.ACTION_CAMERA);
        });
        dialogView.findViewById(R.id.btn_action_gallery).setOnClickListener(v -> {
            root.removeView(mask);
            root.removeView(dialogView);
            listener.accept(PhotoActionActivity.ACTION_GALLERY);
        });
        dialogView.findViewById(R.id.btn_action_cancel).setOnClickListener(v -> {
            root.removeView(mask);
            root.removeView(dialogView);
        });
    }

    private void startPhotoAction(int actionType, String uri) {
        Intent intent = new Intent(this, PhotoActionActivity.class);
        intent.putExtra(PhotoActionActivity.EXTRA_ACTION_TYPE, actionType);
        if (uri != null) intent.putExtra(PhotoActionActivity.EXTRA_IMAGE_URI, uri);
        intent.putExtra(PhotoActionActivity.EXTRA_RECEIVER, new ResultReceiver(mainHandler) {
            @Override
            protected void onReceiveResult(int resultCode, Bundle resultData) {
                if (resultCode == 1 && resultData != null) {
                    String resultUri = resultData.getString(PhotoActionActivity.KEY_RESULT_URI);
                    AutoTrackConfirmState.getInstance().photoPath = resultUri;
                    if (resultUri != null && btnViewPhoto != null) {
                        btnViewPhoto.setVisibility(View.VISIBLE);
                    }
                }
            }
        });
        startActivity(intent);
    }

    private void showSubCategoryDialog(String parentCategory, CategoryAdapter adapter) {
        List<String> subCats = CategoryManager.getSubCategories(this, parentCategory);
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View subCatView = LayoutInflater.from(this).inflate(R.layout.dialog_select_sub_category, null);
        builder.setView(subCatView);
        AlertDialog subCatDialog = builder.create();
        if (subCatDialog.getWindow() != null) {
            subCatDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        TextView tvTitle = subCatView.findViewById(R.id.tv_title);
        tvTitle.setText(parentCategory + " - 选择细分");
        ChipGroup cgSubCategories = subCatView.findViewById(R.id.cg_sub_categories);
        TextView tvEmpty = subCatView.findViewById(R.id.tv_empty);
        View nsvContainer = subCatView.findViewById(R.id.nsv_container);
        Button btnCancel = subCatView.findViewById(R.id.btn_cancel);

        if (subCats.isEmpty()) {
            cgSubCategories.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.VISIBLE);
            nsvContainer.setMinimumHeight(150);
        } else {
            cgSubCategories.setVisibility(View.VISIBLE);
            tvEmpty.setVisibility(View.GONE);
            int bgDefault = ContextCompat.getColor(this, R.color.cat_unselected_bg);
            int bgChecked = ContextCompat.getColor(this, R.color.app_blue);
            int textDefault = ContextCompat.getColor(this, R.color.text_primary);
            int textChecked = ContextCompat.getColor(this, R.color.cat_selected_text);
            int[][] states = new int[][] { new int[] { android.R.attr.state_checked }, new int[] { } };
            ColorStateList bgStateList = new ColorStateList(states, new int[] { bgChecked, bgDefault });
            ColorStateList textStateList = new ColorStateList(states, new int[] { textChecked, textDefault });
            for (String subCatName : subCats) {
                Chip chip = new Chip(this);
                chip.setText(subCatName);
                chip.setCheckable(true);
                chip.setClickable(true);
                chip.setChipBackgroundColor(bgStateList);
                chip.setTextColor(textStateList);
                chip.setChipStrokeWidth(0);
                chip.setCheckedIconVisible(false);
                if (subCatName.equals(selectedSubCategory)) {
                    chip.setChecked(true);
                }
                chip.setOnClickListener(v -> {
                    if (subCatName.equals(selectedSubCategory)) {
                        selectedSubCategory = null;
                        Toast.makeText(this, "已取消细分", Toast.LENGTH_SHORT).show();
                    } else {
                        selectedSubCategory = subCatName;
                        Toast.makeText(this, "已选择: " + subCatName, Toast.LENGTH_SHORT).show();
                    }
                    if (adapter != null) adapter.setSelectedCategory(parentCategory);
                    subCatDialog.dismiss();
                });
                cgSubCategories.addView(chip);
            }
        }
        btnCancel.setOnClickListener(v -> subCatDialog.dismiss());
        subCatDialog.show();
    }
}
