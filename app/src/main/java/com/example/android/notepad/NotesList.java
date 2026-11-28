/*
 * Copyright (C) 2007 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.android.notepad;

import com.example.android.notepad.NotePad;

import android.app.ListActivity;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.app.LoaderManager;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.CursorLoader;
import android.content.Intent;
import android.content.Loader;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ListView;
import android.widget.GridView;
import android.widget.AbsListView;
import android.widget.SimpleCursorAdapter;
import android.widget.SearchView;
import android.widget.TextView;
import android.widget.CheckBox;
import android.widget.Toast;
import android.view.ActionMode;
import android.app.AlertDialog;
import android.os.AsyncTask;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Displays a list of notes. Will display notes from the {@link Uri}
 * provided in the incoming Intent if there is one, otherwise it defaults to displaying the
 * contents of the {@link NotePadProvider}.
 *
 * 列表查询使用 CursorLoader，批量回收与恢复也在后台执行。
 */
public class NotesList extends ListActivity implements LoaderManager.LoaderCallbacks<Cursor> {

    // For logging and debugging
    private static final String TAG = "NotesList";

    /**
     * 列表所需字段；保留标题的列索引，避免影响原有菜单逻辑。
     */
    private static final String[] PROJECTION = new String[]{NotePad.Notes._ID, // 0
            NotePad.Notes.COLUMN_NAME_TITLE, // 1
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, // 2：最后保存时间（毫秒）
            NotePad.Notes.COLUMN_NAME_CATEGORY, // 3：分类编号
            "preview", // 4：仅截取有限正文用于卡片摘要
    };

    private static final int NOTES_LOADER_ID = 0;
    private static final long SEARCH_DELAY_MILLIS = 250;
    private static final String STATE_SEARCH_QUERY = "search_query";
    private static final String STATE_CATEGORY_FILTER = "category_filter";

    private SimpleCursorAdapter mAdapter;
    private SimpleCursorAdapter mCardAdapter;
    private GridView mGridView;
    private boolean mCardsMode;
    private ObjectAnimator mModeAnimator;
    private boolean mInTrash;
    private boolean mTrashBusy;
    private ActionMode mSelectionMode;
    private final java.util.HashSet<Long> mSelectedIds = new java.util.HashSet<>();
    private static final String STATE_SELECTED_IDS = "selected_note_ids";
    private static final String VIEW_PREFERENCES = "note_display";
    private static final String KEY_CARDS_MODE = "cards_mode";
    private TextView mEmptyView;
    private String mSearchQuery = "";
    private int mCategoryFilter = NoteCategories.ALL;

    private FloatingAddButton mFloatingAdd;
    private ObjectAnimator mAddFade;
    private boolean mListResumed;
    private boolean mTouchActive;
    private boolean mListScrolling;
    private final Handler mAddHandler = new Handler();
    private static final long ADD_IDLE_MILLIS = 3000;
    private final Runnable mHideAdd = new Runnable() {
        @Override
        public void run() {
            if (!mListResumed || mTouchActive || mListScrolling) {
                return;
            }
            // 静止满 3 秒才开始淡出，淡出后不再拦截点击。
            mAddFade = ObjectAnimator.ofFloat(mFloatingAdd, "alpha", 1f, 0f);
            mAddFade.setDuration(700);
            mAddFade.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    mFloatingAdd.setVisibility(View.INVISIBLE);
                }
            });
            mAddFade.start();
        }
    };

    // 合并连续输入事件，避免用户每输入一个字符就立即查询数据库。
    private final Handler mSearchHandler = new Handler();
    private final Runnable mSearchRunnable = new Runnable() {
        @Override
        public void run() {
            getLoaderManager().restartLoader(NOTES_LOADER_ID, null, NotesList.this);
        }
    };

    /**
     * onCreate is called when Android starts this Activity from scratch.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.notes_list);
        mInTrash = NotePad.Notes.TRASH_URI.equals(getIntent().getData());
        if (mInTrash) {
            setTitle(R.string.trash_title);
            if (getActionBar() != null) {
                getActionBar().setDisplayHomeAsUpEnabled(true);
            }
        }
        mEmptyView = (TextView) findViewById(android.R.id.empty);
        if (savedInstanceState != null && savedInstanceState.containsKey(STATE_SEARCH_QUERY)) {
            mSearchQuery = savedInstanceState.getString(STATE_SEARCH_QUERY);
            mCategoryFilter = savedInstanceState.getInt(STATE_CATEGORY_FILTER, NoteCategories.ALL);
        }
        updateCategoryFilters();

        // The user does not need to hold down the key to use menu shortcuts.
        setDefaultKeyMode(DEFAULT_KEYS_SHORTCUT);

        /* If no data is given in the Intent that started this Activity, then this Activity
         * was started when the intent filter matched a MAIN action. We should use the default
         * provider URI.
         */
        // Gets the intent that started this Activity.
        Intent intent = getIntent();

        // If there is no data associated with the Intent, sets the data to the default URI, which
        // accesses a list of notes.
        if (intent.getData() == null) {
            intent.setData(NotePad.Notes.CONTENT_URI);
        }

        /*
         * The following two arrays create a "map" between columns in the cursor and view IDs
         * for items in the ListView. Each element in the dataColumns array represents
         * a column name; each element in the viewID array represents the ID of a View.
         * The SimpleCursorAdapter maps them in ascending order to determine where each column
         * value will appear in the ListView.
         */

        // 两个数组按位置对应，将标题、时间和分类绑定到各自控件。
        String[] dataColumns = {NotePad.Notes.COLUMN_NAME_TITLE,
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, NotePad.Notes.COLUMN_NAME_CATEGORY};
        int[] viewIDs = {android.R.id.text1, R.id.note_time, R.id.note_category_label};

        SimpleCursorAdapter adapter = new SelectionAdapter(R.layout.noteslist_item, dataColumns,
                viewIDs);
        mAdapter = adapter;
        mCardAdapter = new SelectionAdapter(R.layout.notesgrid_item,
                new String[]{NotePad.Notes.COLUMN_NAME_TITLE,
                        NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,
                        NotePad.Notes.COLUMN_NAME_CATEGORY, "preview"},
                new int[]{android.R.id.text1, R.id.note_time, R.id.note_category_label,
                        R.id.note_preview});

        // 复用格式化器，并明确使用中国标准时间，避免模拟器默认时区为 UTC。
        final SimpleDateFormat timeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm",
                Locale.getDefault());
        timeFormat.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        final SimpleDateFormat cardTimeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm",
                Locale.CHINA);
        cardTimeFormat.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        SimpleCursorAdapter.ViewBinder binder = new SimpleCursorAdapter.ViewBinder() {
            @Override
            public boolean setViewValue(View view, Cursor cursor, int columnIndex) {
                if (view.getId() == android.R.id.text1) {
                    String title = cursor.getString(columnIndex);
                    ((TextView) view).setText(
                            title == null || title.trim().isEmpty() || "<Untitled>".equals(title)
                                    ? getString(R.string.note_untitled)
                                    : title);
                    return true;
                }
                if (view.getId() == R.id.note_preview) {
                    String preview = cursor.getString(columnIndex);
                    // 摘要只压缩换行；完整正文仍用于搜索与编辑，避免截断笔记本身。
                    preview = preview == null ? "" : preview.replaceAll("\\s+", " ").trim();
                    ((TextView) view).setText(
                            preview.isEmpty() ? getString(R.string.note_preview_empty) : preview);
                    return true;
                }
                if (view.getId() == R.id.note_category_label) {
                    NoteCategories.bind((TextView) view,
                            NoteCategories.normalize(cursor.getInt(columnIndex)));
                    return true;
                }
                // 未单独处理的控件继续使用适配器的默认绑定。
                if (view.getId() != R.id.note_time) {
                    return false;
                }

                TextView timeView = (TextView) view;
                if (cursor.isNull(columnIndex)) {
                    // 条目会被复用，空值时也必须清除上一条笔记留下的时间。
                    timeView.setText("");
                } else {
                    long timestamp = cursor.getLong(columnIndex);
                    String formattedTime = timeFormat.format(new Date(timestamp));
                    timeView.setText("card".equals(view.getTag())
                            ? cardTimeFormat.format(new Date(timestamp))
                            : getString(R.string.note_updated_at, formattedTime));
                }

                // 返回 true，避免适配器将格式化结果覆盖为原始毫秒值。
                return true;
            }
        };
        adapter.setViewBinder(binder);
        mCardAdapter.setViewBinder(binder);

        // Sets the ListView's adapter to be the cursor adapter that was just created.
        setListAdapter(adapter);
        mGridView = (GridView) findViewById(R.id.notes_grid);
        mGridView.setAdapter(mCardAdapter);
        mGridView.setOnItemClickListener(
                (parent, view, position, id) -> onListItemClick(getListView(), view, position, id));
        // 长按只进入多选，不再弹出会打断连续勾选的上下文菜单。
        AdapterView.OnItemLongClickListener longClick = (parent, view, position, id) -> {
            if (!mTrashBusy) {
                ensureSelectionMode();
                toggleSelection(id);
            }
            return true;
        };
        getListView().setOnItemLongClickListener(longClick);
        mGridView.setOnItemLongClickListener(longClick);
        mCardsMode = getSharedPreferences(VIEW_PREFERENCES, MODE_PRIVATE).getBoolean(KEY_CARDS_MODE,
                false);
        findViewById(R.id.view_mode_list).setOnClickListener(view -> setCardsMode(false));
        findViewById(R.id.view_mode_cards).setOnClickListener(view -> setCardsMode(true));
        updateDisplayMode();
        mFloatingAdd = (FloatingAddButton) findViewById(R.id.floating_add);
        mFloatingAdd.setOnClickListener(view -> createNote());
        if (savedInstanceState != null) {
            long[] selected = savedInstanceState.getLongArray(STATE_SELECTED_IDS);
            if (selected != null && selected.length > 0) {
                ensureSelectionMode();
                for (long selectedId : selected) {
                    mSelectedIds.add(selectedId);
                }
                refreshSelection();
            }
        }
        // 惯性滚动也算“移动”，只有停止滚动后才开始计算静止时间。
        AbsListView.OnScrollListener scrollListener = new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int state) {
                if (view.getVisibility() != View.VISIBLE) {
                    return;
                }
                mListScrolling = state != SCROLL_STATE_IDLE;
                revealAddButton();
            }

            @Override
            public void onScroll(AbsListView view, int first, int visible, int total) {
            }
        };
        getListView().setOnScrollListener(scrollListener);
        mGridView.setOnScrollListener(scrollListener);

        SearchView searchView = (SearchView) findViewById(R.id.search_notes);
        // 先恢复文本再注册监听，避免旋转屏幕时触发多余查询。
        searchView.setQuery(mSearchQuery, false);
        searchView.clearFocus();
        searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                mSearchQuery = query.trim();
                mSearchHandler.removeCallbacks(mSearchRunnable);
                mSearchRunnable.run();
                searchView.clearFocus();
                return true;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                finishSelection();
                revealAddButton();
                mSearchQuery = newText.trim();
                mSearchHandler.removeCallbacks(mSearchRunnable);
                mSearchHandler.postDelayed(mSearchRunnable, SEARCH_DELAY_MILLIS);
                return true;
            }
        });
        // 重新按恢复后的关键词加载，避免旋转时复用到输入防抖前的旧查询。
        getLoaderManager().restartLoader(NOTES_LOADER_ID, null, this);
    }

    /**
     * 根据关键词创建后台查询，标题或正文任意一项包含关键词即可匹配。
     */
    @Override
    public Loader<Cursor> onCreateLoader(int id, Bundle args) {
        mEmptyView.setText(R.string.notes_loading);
        String selection = null;
        String[] selectionArgs = null;
        if (!mSearchQuery.isEmpty()) {
            // 参数绑定避免将用户输入拼接进 SQL；转义通配符以按原文字面查询。
            String escapedQuery = mSearchQuery.replace("\\", "\\\\").replace("%", "\\%")
                    .replace("_", "\\_");
            String pattern = "%" + escapedQuery + "%";
            selection = "(" + NotePad.Notes.COLUMN_NAME_TITLE + " LIKE ? ESCAPE '\\' OR "
                    + NotePad.Notes.COLUMN_NAME_NOTE + " LIKE ? ESCAPE '\\')";
            selectionArgs = new String[]{pattern, pattern};
        }

        if (mCategoryFilter != NoteCategories.ALL) {
            // 分类条件与已加括号的标题/正文条件使用 AND 组合，避免 OR 越过分类。
            String categorySelection = NotePad.Notes.COLUMN_NAME_CATEGORY + " = ?";
            if (selection == null) {
                selection = categorySelection;
                selectionArgs = new String[]{String.valueOf(mCategoryFilter)};
            } else {
                selection += " AND " + categorySelection;
                selectionArgs = new String[]{selectionArgs[0], selectionArgs[1],
                        String.valueOf(mCategoryFilter)};
            }
        }

        // 列表与卡片共享后台查询，仅加载 240 字符摘要，不读取完整长文。
        return new CursorLoader(this, getIntent().getData(), PROJECTION, selection, selectionArgs,
                mInTrash
                        ? NotePad.Notes.COLUMN_NAME_DELETED_AT + " DESC, _id DESC"
                        : NotePad.Notes.DEFAULT_SORT_ORDER);
    }

    @Override
    public void onLoadFinished(Loader<Cursor> loader, Cursor data) {
        mEmptyView.setText(mSearchQuery.isEmpty() && mCategoryFilter == NoteCategories.ALL
                ? (mInTrash ? R.string.trash_empty : R.string.notes_empty)
                : R.string.notes_search_empty);
        // CursorLoader 管理游标的关闭；这里仅交换游标，不能手动关闭旧游标。
        mAdapter.swapCursor(data);
        mCardAdapter.swapCursor(data);
        // 后台数据变化后清理已不在当前结果中的 ID，避免按旧位置操作另一篇笔记。
        if (!mSelectedIds.isEmpty()) {
            java.util.HashSet<Long> visibleIds = new java.util.HashSet<>();
            int oldPosition = data.getPosition();
            for (int position = 0; position < data.getCount(); position++) {
                data.moveToPosition(position);
                visibleIds.add(data.getLong(0));
            }
            data.moveToPosition(oldPosition);
            mSelectedIds.retainAll(visibleIds);
        }
        refreshSelection();
        updateDisplayMode();
    }

    @Override
    public void onLoaderReset(Loader<Cursor> loader) {
        mAdapter.swapCursor(null);
        mCardAdapter.swapCursor(null);
        updateDisplayMode();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putLongArray(STATE_SELECTED_IDS, selectedIds());
        outState.putString(STATE_SEARCH_QUERY, mSearchQuery);
        outState.putInt(STATE_CATEGORY_FILTER, mCategoryFilter);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        // 防止界面销毁后，尚未执行的输入回调继续访问 Activity。
        mSearchHandler.removeCallbacks(mSearchRunnable);
        mAddHandler.removeCallbacks(mHideAdd);
        if (mModeAnimator != null) {
            mModeAnimator.cancel();
        }
        super.onDestroy();
    }

    /** 切换仅影响展示，保留搜索、分类、笔记顺序和各视图的滚动位置。 */
    private void setCardsMode(boolean cardsMode) {
        if (mCardsMode == cardsMode) {
            return;
        }
        mCardsMode = cardsMode;
        mListScrolling = false;
        getSharedPreferences(VIEW_PREFERENCES, MODE_PRIVATE).edit()
                .putBoolean(KEY_CARDS_MODE, cardsMode).apply();
        updateDisplayMode();
        // 只在用户切换模式时淡入内容，搜索刷新不重复播放；页面背景始终保持不透明。
        View content = mCardsMode ? mGridView : getListView();
        if (content.getVisibility() == View.VISIBLE) {
            ObjectAnimator animator = ObjectAnimator.ofFloat(content, "alpha", 0.65f, 1f);
            animator.setDuration(160);
            animator.setInterpolator(new android.view.animation.DecelerateInterpolator());
            mModeAnimator = animator;
            animator.start();
        }
        revealAddButton();
    }

    /** 两种控件共用一个空状态，由这里统一管理，避免空列表重新显示旧模式。 */
    private void updateDisplayMode() {
        if (mModeAnimator != null) {
            mModeAnimator.cancel();
            mModeAnimator = null;
        }
        getListView().setAlpha(1f);
        mGridView.setAlpha(1f);
        boolean empty = mAdapter.getCount() == 0;
        getListView().setVisibility(!mCardsMode && !empty ? View.VISIBLE : View.GONE);
        mGridView.setVisibility(mCardsMode && !empty ? View.VISIBLE : View.GONE);
        mEmptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        View surface = findViewById(R.id.notes_surface);
        surface.setBackgroundResource(
                mCardsMode ? android.R.color.transparent : R.drawable.notes_list_background);
        findViewById(R.id.view_mode_list).setSelected(!mCardsMode);
        findViewById(R.id.view_mode_cards).setSelected(mCardsMode);
    }

    /** 点击分类立即筛选；清空搜索框只清空关键词，不清空当前分类。 */
    private void updateCategoryFilters() {
        ViewGroup filters = (ViewGroup) findViewById(R.id.category_filters);
        NoteCategories.populateFilters(filters, mCategoryFilter, category -> {
            finishSelection();
            mCategoryFilter = category;
            updateCategoryFilters();
            mSearchHandler.removeCallbacks(mSearchRunnable);
            mSearchRunnable.run();
        });
    }

    /**
     * Called when the user clicks the device's Menu button the first time for
     * this Activity. Android passes in a Menu object that is populated with items.
     *
     * Sets up a menu that provides the Insert option plus a list of alternative actions for
     * this Activity. Other applications that want to handle notes can "register" themselves in
     * Android by providing an intent filter that includes the category ALTERNATIVE and the
     * mimeTYpe NotePad.Notes.CONTENT_TYPE. If they do this, the code in onCreateOptionsMenu()
     * will add the Activity that contains the intent filter to its list of options. In effect,
     * the menu will offer the user other applications that can handle notes.
     * @param menu A Menu object, to which menu items should be added.
     * @return True, always. The menu should be displayed.
     */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate menu from XML resource
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_options_menu, menu);
        menu.findItem(R.id.menu_trash).setVisible(!mInTrash);
        menu.findItem(R.id.menu_paste).setVisible(!mInTrash);

        // Generate any additional actions that can be performed on the
        // overall list.  In a normal install, there are no additional
        // actions found here, but this allows other applications to extend
        // our menu with their own actions.
        Intent intent = new Intent(null, getIntent().getData());
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        super.onPrepareOptionsMenu(menu);
        if (mInTrash) {
            menu.removeGroup(Menu.CATEGORY_ALTERNATIVE);
            return true;
        }

        // The paste menu item is enabled if there is data on the clipboard.
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);

        MenuItem mPasteItem = menu.findItem(R.id.menu_paste);

        // If the clipboard contains an item, enables the Paste option on the menu.
        if (clipboard.hasPrimaryClip()) {
            mPasteItem.setEnabled(true);
        } else {
            // If the clipboard is empty, disables the menu's Paste option.
            mPasteItem.setEnabled(false);
        }

        // Gets the number of notes currently being displayed.
        final boolean haveItems = getListAdapter().getCount() > 0;

        // If there are any notes in the list (which implies that one of
        // them is selected), then we need to generate the actions that
        // can be performed on the current selection.  This will be a combination
        // of our own specific actions along with any extensions that can be
        // found.
        if (haveItems) {

            // This is the selected item.
            Uri uri = ContentUris.withAppendedId(getIntent().getData(), getSelectedItemId());

            // Creates an array of Intents with one element. This will be used to send an Intent
            // based on the selected menu item.
            Intent[] specifics = new Intent[1];

            // Sets the Intent in the array to be an EDIT action on the URI of the selected note.
            specifics[0] = new Intent(Intent.ACTION_EDIT, uri);

            // Creates an array of menu items with one element. This will contain the EDIT option.
            MenuItem[] items = new MenuItem[1];

            // Creates an Intent with no specific action, using the URI of the selected note.
            Intent intent = new Intent(null, uri);

            /* Adds the category ALTERNATIVE to the Intent, with the note ID URI as its
             * data. This prepares the Intent as a place to group alternative options in the
             * menu.
             */
            intent.addCategory(Intent.CATEGORY_ALTERNATIVE);

            /*
             * Add alternatives to the menu
             */
            menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, // Add the Intents as options in the alternatives group.
                    Menu.NONE, // A unique item ID is not required.
                    Menu.NONE, // The alternatives don't need to be in order.
                    null, // The caller's name is not excluded from the group.
                    specifics, // These specific options must appear first.
                    intent, // These Intent objects map to the options in specifics.
                    Menu.NONE, // No flags are required.
                    items // The menu items generated from the specifics-to-
                          // Intents mapping
            );
            // If the Edit menu item exists, adds shortcuts for it.
            if (items[0] != null) {

                // Sets the Edit menu item shortcut to numeric "1", letter "e"
                items[0].setShortcut('1', 'e');
            }
        } else {
            // If the list is empty, removes any existing alternative actions from the menu
            menu.removeGroup(Menu.CATEGORY_ALTERNATIVE);
        }

        // Displays the menu
        return true;
    }

    /**
     * This method is called when the user selects an option from the menu, but no item
     * in the list is selected. If the option was INSERT, then a new Intent is sent out with action
     * ACTION_INSERT. The data from the incoming Intent is put into the new Intent. In effect,
     * this triggers the NoteEditor activity in the NotePad application.
     *
     * If the item was not INSERT, then most likely it was an alternative option from another
     * application. The parent method is called to process the item.
     * @param item The menu item that was selected by the user
     * @return True, if the INSERT menu item was selected; otherwise, the result of calling
     * the parent method.
     */
    @Override
    protected void onResume() {
        super.onResume();
        mListResumed = true;
        mTouchActive = false;
        mListScrolling = false;
        AppearanceSettings.apply(this);
        revealAddButton();
    }

    @Override
    protected void onPause() {
        mListResumed = false;
        mAddHandler.removeCallbacks(mHideAdd);
        if (mAddFade != null) {
            mAddFade.cancel();
            mAddFade = null;
        }
        super.onPause();
    }

    /** 不消费触摸事件，保证笔记点击、长按、搜索与滚动继续交给原控件处理。 */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean handled = super.dispatchTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            mTouchActive = true;
            revealAddButton();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            mTouchActive = false;
            revealAddButton();
        }
        return handled;
    }

    /** 触摸或滚动时立即恢复，手指释放且滚动结束后重新计时。 */
    private void revealAddButton() {
        if (!mListResumed || mFloatingAdd == null) {
            return;
        }
        if (mInTrash || mSelectionMode != null) {
            mAddHandler.removeCallbacks(mHideAdd);
            if (mAddFade != null) {
                mAddFade.cancel();
                mAddFade = null;
            }
            mFloatingAdd.setVisibility(View.GONE);
            return;
        }
        mAddHandler.removeCallbacks(mHideAdd);
        if (mAddFade != null) {
            mAddFade.cancel();
            mAddFade = null;
        }
        mFloatingAdd.setAlpha(1f);
        mFloatingAdd.setVisibility(View.VISIBLE);
        if (!mTouchActive && !mListScrolling) {
            mAddHandler.postDelayed(mHideAdd, ADD_IDLE_MILLIS);
        }
    }

    /** 浮动加号沿用原来的新增逻辑，并继承当前选中的分类。 */
    private void createNote() {
        startActivity(new Intent(Intent.ACTION_INSERT, getIntent().getData()).putExtra(
                NoteCategories.EXTRA_CATEGORY, NoteCategories.normalize(mCategoryFilter)));
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home && mInTrash) {
            finish();
            return true;
        }
        if (item.getItemId() == R.id.menu_trash) {
            startActivity(new Intent(this, NotesList.class).setData(NotePad.Notes.TRASH_URI));
            return true;
        }
        if (item.getItemId() == R.id.menu_palette) {
            AppearanceSettings.showPicker(this);
            return true;
        }
        if (item.getItemId() == R.id.menu_paste) {
            /*
             * Launches a new Activity using an Intent. The intent filter for the Activity
             * has to have action ACTION_PASTE. No category is set, so DEFAULT is assumed.
             * In effect, this starts the NoteEditor Activity in NotePad.
             */
            startActivity(new Intent(Intent.ACTION_PASTE, getIntent().getData()));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /**
     * This method is called when the user clicks a note in the displayed list.
     *
     * This method handles incoming actions of either PICK (get data from the provider) or
     * GET_CONTENT (get or create data). If the incoming action is EDIT, this method sends a
     * new Intent to start NoteEditor.
     * @param l The ListView that contains the clicked item
     * @param v The View of the individual item
     * @param position The position of v in the displayed list
     * @param id The row ID of the clicked item
     */
    @Override
    protected void onListItemClick(ListView l, View v, int position, long id) {
        if (mTrashBusy) {
            return;
        }
        if (mSelectionMode != null) {
            toggleSelection(id);
            return;
        }
        if (mInTrash) {
            new AlertDialog.Builder(this).setTitle(R.string.restore_note)
                    .setMessage(R.string.restore_note_message)
                    .setNegativeButton(R.string.button_cancel, null)
                    .setNeutralButton(R.string.delete_forever,
                            (dialog, which) -> confirmPermanentDelete(new long[]{id}))
                    .setPositiveButton(R.string.restore_note,
                            (dialog, which) -> changeTrashState(new long[]{id}))
                    .show();
            return;
        }

        // Constructs a new URI from the incoming URI and the row ID
        Uri uri = ContentUris.withAppendedId(getIntent().getData(), id);

        // Gets the action from the incoming Intent
        String action = getIntent().getAction();

        // Handles requests for note data
        if (Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action)) {

            // Sets the result to return to the component that called this Activity. The
            // result contains the new URI
            setResult(RESULT_OK, new Intent().setData(uri));
        } else {

            // Sends out an Intent to start an Activity that can handle ACTION_EDIT. The
            // Intent's data is the note ID URI. The effect is to call NoteEdit.
            startActivity(new Intent(Intent.ACTION_EDIT, uri));
        }
    }

    /** 两种展示共用按 ID 保存的选区，滚动复用、排序和模式切换均不会选错笔记。 */
    private class SelectionAdapter extends SimpleCursorAdapter {
        SelectionAdapter(int layout, String[] from, int[] to) {
            super(NotesList.this, layout, null, from, to, 0);
        }

        @Override
        public void bindView(View view, Context context, Cursor cursor) {
            super.bindView(view, context, cursor);
            boolean checked = mSelectedIds.contains(cursor.getLong(0));
            view.setActivated(checked);
            view.setSelected(checked);
            CheckBox mark = (CheckBox) view.findViewById(R.id.note_selection);
            mark.setVisibility(mSelectionMode == null ? View.GONE : View.VISIBLE);
            mark.setChecked(checked);
        }
    }

    private long[] selectedIds() {
        long[] ids = new long[mSelectedIds.size()];
        int i = 0;
        for (long id : mSelectedIds) {
            ids[i++] = id;
        }
        return ids;
    }

    private void toggleSelection(long id) {
        if (!mSelectedIds.remove(id)) {
            mSelectedIds.add(id);
        }
        refreshSelection();
    }

    private void refreshSelection() {
        if (mSelectionMode != null) {
            mSelectionMode.setTitle(getString(R.string.selected_notes, mSelectedIds.size()));
            mSelectionMode.invalidate();
        }
        mAdapter.notifyDataSetChanged();
        mCardAdapter.notifyDataSetChanged();
        // ListActivity 的空状态监听会在数据通知后自动显示 ListView，需重新应用当前模式。
        // 否则在卡片模式勾选笔记时，隐藏的列表会浮现在卡片后面。
        updateDisplayMode();
    }

    private void finishSelection() {
        if (mSelectionMode != null) {
            mSelectionMode.finish();
        }
    }

    private void ensureSelectionMode() {
        if (mSelectionMode != null) {
            return;
        }
        mSelectionMode = startActionMode(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                getMenuInflater().inflate(R.menu.note_selection_menu, menu);
                menu.findItem(R.id.selection_apply)
                        .setTitle(mInTrash ? R.string.restore_note : R.string.move_to_trash);
                menu.findItem(R.id.selection_delete_forever).setVisible(mInTrash);
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                menu.findItem(R.id.selection_apply)
                        .setEnabled(!mTrashBusy && !mSelectedIds.isEmpty());
                menu.findItem(R.id.selection_all).setEnabled(!mTrashBusy);
                menu.findItem(R.id.selection_delete_forever)
                        .setEnabled(!mTrashBusy && !mSelectedIds.isEmpty());
                return true;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                if (mTrashBusy) {
                    return true;
                }
                if (item.getItemId() == R.id.selection_all) {
                    Cursor cursor = mAdapter.getCursor();
                    if (cursor != null) {
                        int oldPosition = cursor.getPosition();
                        boolean clear = mSelectedIds.size() == cursor.getCount();
                        mSelectedIds.clear();
                        if (!clear) {
                            for (int i = 0; i < cursor.getCount(); i++) {
                                cursor.moveToPosition(i);
                                mSelectedIds.add(cursor.getLong(0));
                            }
                        }
                        cursor.moveToPosition(oldPosition);
                        refreshSelection();
                    }
                    return true;
                }
                if (item.getItemId() == R.id.selection_delete_forever && mInTrash) {
                    confirmPermanentDelete(selectedIds());
                    return true;
                }
                if (item.getItemId() == R.id.selection_apply) {
                    final long[] ids = selectedIds();
                    if (mInTrash) {
                        changeTrashState(ids);
                    } else {
                        new AlertDialog.Builder(NotesList.this).setTitle(R.string.move_to_trash)
                                .setMessage(
                                        getString(R.string.recycle_selected_message, ids.length))
                                .setNegativeButton(R.string.button_cancel, null)
                                .setPositiveButton(R.string.move_to_trash,
                                        (dialog, which) -> changeTrashState(ids))
                                .show();
                    }
                    return true;
                }
                return false;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
                mSelectionMode = null;
                mSelectedIds.clear();
                refreshSelection();
                revealAddButton();
            }
        });
        revealAddButton();
    }

    /** 批量写入放在后台，一次 SQL 完成；失败时保留选区，允许用户重试。 */
    private void changeTrashState(long[] ids) {
        changeTrashState(ids, false);
    }

    /** 永久删除使用独立的二次确认；对话框打开时固定 ID，避免选区变化误删。 */
    private void confirmPermanentDelete(long[] ids) {
        if (!mInTrash || mTrashBusy || ids.length == 0) {
            return;
        }
        new AlertDialog.Builder(this).setTitle(R.string.delete_forever)
                .setMessage(getString(R.string.delete_forever_message, ids.length))
                .setNegativeButton(R.string.button_cancel, null)
                .setPositiveButton(R.string.delete_forever,
                        (dialog, which) -> changeTrashState(ids, true))
                .show();
    }

    private void changeTrashState(long[] ids, boolean permanentlyDelete) {
        if (mTrashBusy || ids.length == 0) {
            return;
        }
        mTrashBusy = true;
        refreshSelection();
        final android.content.ContentResolver resolver = getApplicationContext()
                .getContentResolver();
        new AsyncTask<Void, Void, Integer>() {
            @Override
            protected Integer doInBackground(Void... ignored) {
                try {
                    return permanentlyDelete
                            ? TrashOperations.permanentlyDelete(resolver, ids)
                            : TrashOperations.setTrashed(resolver, ids, !mInTrash);
                } catch (RuntimeException error) {
                    Log.e(TAG, "回收站操作失败", error);
                    return -1;
                }
            }

            @Override
            protected void onPostExecute(Integer count) {
                mTrashBusy = false;
                if (isFinishing() || (android.os.Build.VERSION.SDK_INT >= 17 && isDestroyed())) {
                    return;
                }
                if (count >= 0) {
                    finishSelection();
                    int message = permanentlyDelete
                            ? R.string.deleted_forever_notes
                            : mInTrash ? R.string.restored_notes : R.string.recycled_notes;
                    Toast.makeText(NotesList.this, getString(message, count), Toast.LENGTH_SHORT)
                            .show();
                } else {
                    refreshSelection();
                    Toast.makeText(NotesList.this, R.string.trash_operation_failed,
                            Toast.LENGTH_LONG).show();
                }
            }
        }.execute();
    }

    @Override
    public void onBackPressed() {
        if (mSelectionMode != null) {
            finishSelection();
        } else {
            super.onBackPressed();
        }
    }
}
