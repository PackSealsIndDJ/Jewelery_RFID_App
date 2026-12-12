package com.pda.uhfdemo;

import android.annotation.SuppressLint;
import android.app.ProgressDialog;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.View;

import com.coder.zzq.smartshow.toast.SmartToast;
import com.gg.reader.api.dal.GClient;
import com.gg.reader.api.protocol.gx.MsgBaseStop;
import com.gg.reader.api.utils.StringUtils;
import com.gg.reader.api.utils.ThreadPoolUtils;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.gxwl.device.reader.dal.SerialPort;
import com.pda.uhfdemo.fragment.gb.BindFragmentGB;
import com.pda.uhfdemo.fragment.gb.FindFragmentGB;
import com.pda.uhfdemo.fragment.gb.ReadFragmentGB;
import com.pda.uhfdemo.fragment.gb.SettingFragmentGB;
import com.pda.uhfdemo.fragment.gb.WriteFragmentGB;
import com.pda.uhfdemo.fragment.gjb.BindFragmentGJB;
import com.pda.uhfdemo.fragment.gjb.FindFragmentGJB;
import com.pda.uhfdemo.fragment.gjb.ReadFragmentGJB;
import com.pda.uhfdemo.fragment.gjb.SettingFragmentGJB;
import com.pda.uhfdemo.fragment.gjb.WriteFragmentGJB;
import com.pda.uhfdemo.fragment.sixb.BindFragment6b;
import com.pda.uhfdemo.fragment.sixb.FindFragment6b;
import com.pda.uhfdemo.fragment.sixb.ReadFragment6b;
import com.pda.uhfdemo.fragment.sixb.SettingFragment6b;
import com.pda.uhfdemo.fragment.sixb.WriteFragment6b;
import com.pda.uhfdemo.fragment.sixc.BindFragment6c;
import com.pda.uhfdemo.fragment.sixc.FindFragment6c;
import com.pda.uhfdemo.fragment.sixc.ReadFragment6c;
import com.pda.uhfdemo.fragment.sixc.SettingFragment6c;
import com.pda.uhfdemo.fragment.sixc.WriteFragment6c;
import com.pda.uhfdemo.fragment.tl.BindFragmentTL;
import com.pda.uhfdemo.fragment.tl.FindFragmentTL;
import com.pda.uhfdemo.fragment.tl.ReadFragmentTL;
import com.pda.uhfdemo.fragment.tl.SettingFragmentTL;
import com.pda.uhfdemo.fragment.tl.WriteFragmentTL;
import com.pda.uhfdemo.utils.GlobalClient;
import com.pda.uhfdemo.utils.CsvImportManager;
import com.pda.uhfdemo.utils.LocalManageUtil;
import com.pda.uhfdemo.utils.PowerUtil;
import com.pda.uhfdemo.utils.Toast;
import com.tencent.mmkv.MMKV;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import androidx.annotation.NonNull;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import butterknife.BindView;
import butterknife.ButterKnife;


public class MainActivity extends AppCompatActivity {


    @BindView(R.id.nav_view)
    BottomNavigationView navView;
    GClient client = GlobalClient.getClient();
    private final List<Fragment> fragments = new ArrayList<>();
    private int selectedId;
    MMKV mmkv = MMKV.defaultMMKV();
    private android.widget.Button scanModeButton;
    private View scannerToolsBar;
    private boolean bindImportMode;
    private ActivityResultLauncher<String[]> bindFilePicker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setSupportActionBar(findViewById(R.id.toolbar));
        LocalManageUtil.saveSelectLanguage(this, 0);
        ButterKnife.bind(this);
        scannerToolsBar = findViewById(R.id.scanner_tools_bar);
        findViewById(R.id.open_scanner_tools).setOnClickListener(v ->
                startActivity(new android.content.Intent(MainActivity.this, ScannerToolsActivity.class)));
        scanModeButton = findViewById(R.id.scan_mode_button);
        bindFilePicker = registerForActivityResult(new ActivityResultContracts.OpenDocument(),
                this::onBindFileSelected);
        updateScanModeLabel();
        scanModeButton.setOnClickListener(v -> {
            if (bindImportMode) {
                bindFilePicker.launch(new String[]{"text/csv", "application/csv",
                        "text/comma-separated-values", "application/vnd.ms-excel",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/vnd.ms-excel.sheet.macroEnabled.12",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.template",
                        "application/vnd.ms-excel.template.macroEnabled.12",
                        "application/msexcel", "application/xls", "application/xlsx"});
            } else {
                boolean singleMode = !mmkv.decodeBool("scan_single_mode", false);
                mmkv.encode("scan_single_mode", singleMode);
                updateScanModeLabel();
            }
        });
        int tagProtocol = mmkv.decodeInt("set_tag_protocol", 0);
        switch (tagProtocol) {
            case 0:
                load6cFragments();
                break;
            case 1:
                load6bFragments();
                break;
            case 2:
                loadGBFragments();
                break;
            case 3:
                loadGJBFragments();
                break;
            case 4:
                loadTLFragments();
                break;
        }
//    init();
    }

    private void updateScanModeLabel() {
        if (scanModeButton == null) {
            return;
        }
        if (bindImportMode) {
            scanModeButton.setText(R.string.bind_import_csv);
        } else {
            scanModeButton.setText(mmkv.decodeBool("scan_single_mode", false)
                    ? R.string.scan_mode_single : R.string.scan_mode_bulk);
        }
    }

    private void onBindFileSelected(Uri uri) {
        if (uri == null) {
            return;
        }
        ProgressDialog progress = new ProgressDialog(this);
        progress.setProgressStyle(ProgressDialog.STYLE_SPINNER);
        progress.setMessage(getString(R.string.bind_import_progress));
        progress.setCancelable(false);
        progress.show();
        CsvImportManager.importFile(getContentResolver(), getCacheDir(), uri,
                new CsvImportManager.Callback() {
            @Override
            public void onComplete(com.pda.uhfdemo.utils.BindingStore.ImportSummary result) {
                if (progress.isShowing()) {
                    progress.dismiss();
                }
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                Fragment bindFragment = fragments.size() > 1 ? fragments.get(1) : null;
                if (bindFragment instanceof CsvImportManager.BindingListRefreshListener) {
                    ((CsvImportManager.BindingListRefreshListener) bindFragment).refreshBindings();
                }
                String message = getString(R.string.bind_import_success, result.getImportedCount());
                if (result.getDuplicateCount() > 0) {
                    message += "\n" + getString(R.string.bind_import_duplicates,
                            result.getDuplicateCount());
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.bind_import_result)
                        .setMessage(message)
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            }

            @Override
            public void onError(String message) {
                if (progress.isShowing()) {
                    progress.dismiss();
                }
                if (!isFinishing() && !isDestroyed()) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle(R.string.bind_import_error_title)
                            .setMessage(message)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                }
            }
        });
    }

    // Load all fragments
    private void load6cFragments() {
        fragments.add(new ReadFragment6c());
        fragments.add(new BindFragment6c());
        fragments.add(new FindFragment6c());
        fragments.add(new WriteFragment6c());
        fragments.add(new SettingFragment6c());
        FragmentManager manager = getSupportFragmentManager();
        FragmentTransaction transaction = manager.beginTransaction();
        for (Fragment fragment : fragments) {
            transaction.add(R.id.nav_host_fragment_activity_main, fragment, fragment.getClass().getName());
            if (!(fragment instanceof ReadFragment6c)) {
                transaction.hide(fragment);
            }
        }
        transaction.commitAllowingStateLoss();
        navView.setOnItemSelectedListener(new BottomNavigationView.OnItemSelectedListener() {
            @SuppressLint("NonConstantResourceId")
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem menuItem) {
                switch (menuItem.getItemId()) {
                    case R.id.navigation_inventory:
                        showFragment(fragments.get(0), fragments.get(selectedId));
                        selectedId = 0;
                        break;
                    case R.id.navigation_bind:
                        showFragment(fragments.get(1), fragments.get(selectedId));
                        selectedId = 1;
                        break;
                    case R.id.navigation_find:
                        showFragment(fragments.get(2), fragments.get(selectedId));
                        selectedId = 2;
                        break;
                    case R.id.navigation_write:
                        client.onTagEpcLog = null;
                        client.onTagEpcOver = null;
                        showFragment(fragments.get(3), fragments.get(selectedId));
                        selectedId = 3;
                        break;
                    case R.id.navigation_setting:
                        SettingFragment6c settingFragment6c = (SettingFragment6c) fragments.get(4);
                        showFragment(settingFragment6c, fragments.get(selectedId));
                        settingFragment6c.initQuery();
                        selectedId = 4;
                        break;
                    default:
                        break;
                }
                return true;
            }
        });
    }

    private void load6bFragments() {
        fragments.add(new ReadFragment6b());
        fragments.add(new BindFragment6b());
        fragments.add(new FindFragment6b());
        fragments.add(new WriteFragment6b());
        fragments.add(new SettingFragment6b());
        FragmentManager manager = getSupportFragmentManager();
        FragmentTransaction transaction = manager.beginTransaction();
        for (Fragment fragment : fragments) {
            transaction.add(R.id.nav_host_fragment_activity_main, fragment, fragment.getClass().getName());
            if (!(fragment instanceof ReadFragment6b)) {
                transaction.hide(fragment);
            }
        }
        transaction.commitAllowingStateLoss();
        navView.setOnItemSelectedListener(new BottomNavigationView.OnItemSelectedListener() {
            @SuppressLint("NonConstantResourceId")
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem menuItem) {
                switch (menuItem.getItemId()) {
                    case R.id.navigation_inventory:
                        showFragment(fragments.get(0), fragments.get(selectedId));
                        selectedId = 0;
                        break;
                    case R.id.navigation_bind:
                        showFragment(fragments.get(1), fragments.get(selectedId));
                        selectedId = 1;
                        break;
                    case R.id.navigation_find:
                        showFragment(fragments.get(2), fragments.get(selectedId));
                        selectedId = 2;
                        break;
                    case R.id.navigation_write:
                        client.onTag6bLog = null;
                        client.onTag6bOver = null;
                        showFragment(fragments.get(3), fragments.get(selectedId));
                        selectedId = 3;
                        break;
                    case R.id.navigation_setting:
                        SettingFragment6b settingFragment6b = (SettingFragment6b) fragments.get(4);
                        showFragment(settingFragment6b, fragments.get(selectedId));
                        settingFragment6b.initQuery();
                        selectedId = 4;
                        break;
                    default:
                        break;
                }
                return true;
            }
        });
    }

    private void loadGBFragments() {
        fragments.add(new ReadFragmentGB());
        fragments.add(new BindFragmentGB());
        fragments.add(new FindFragmentGB());
        fragments.add(new WriteFragmentGB());
        fragments.add(new SettingFragmentGB());
        FragmentManager manager = getSupportFragmentManager();
        FragmentTransaction transaction = manager.beginTransaction();
        for (Fragment fragment : fragments) {
            transaction.add(R.id.nav_host_fragment_activity_main, fragment, fragment.getClass().getName());
            if (!(fragment instanceof ReadFragmentGB)) {
                transaction.hide(fragment);
            }
        }
        transaction.commitAllowingStateLoss();
        navView.setOnItemSelectedListener(new BottomNavigationView.OnItemSelectedListener() {
            @SuppressLint("NonConstantResourceId")
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem menuItem) {
                switch (menuItem.getItemId()) {
                    case R.id.navigation_inventory:
                        showFragment(fragments.get(0), fragments.get(selectedId));
                        selectedId = 0;
                        break;
                    case R.id.navigation_bind:
                        showFragment(fragments.get(1), fragments.get(selectedId));
                        selectedId = 1;
                        break;
                    case R.id.navigation_find:
                        showFragment(fragments.get(2), fragments.get(selectedId));
                        selectedId = 2;
                        break;
                    case R.id.navigation_write:
                        client.onTagGbLog = null;
                        client.onTagGbOver = null;
                        showFragment(fragments.get(3), fragments.get(selectedId));
                        selectedId = 3;
                        break;
                    case R.id.navigation_setting:
                        SettingFragmentGB settingFragmentGb = (SettingFragmentGB) fragments.get(4);
                        showFragment(settingFragmentGb, fragments.get(selectedId));
                        settingFragmentGb.initQuery();
                        selectedId = 4;
                        break;
                    default:
                        break;
                }
                return true;
            }
        });
    }

    private void loadGJBFragments() {
        fragments.add(new ReadFragmentGJB());
        fragments.add(new BindFragmentGJB());
        fragments.add(new FindFragmentGJB());
        fragments.add(new WriteFragmentGJB());
        fragments.add(new SettingFragmentGJB());
        FragmentManager manager = getSupportFragmentManager();
        FragmentTransaction transaction = manager.beginTransaction();
        for (Fragment fragment : fragments) {
            transaction.add(R.id.nav_host_fragment_activity_main, fragment, fragment.getClass().getName());
            if (!(fragment instanceof ReadFragmentGJB)) {
                transaction.hide(fragment);
            }
        }
        transaction.commitAllowingStateLoss();
        navView.setOnItemSelectedListener(new BottomNavigationView.OnItemSelectedListener() {
            @SuppressLint("NonConstantResourceId")
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem menuItem) {
                switch (menuItem.getItemId()) {
                    case R.id.navigation_inventory:
                        showFragment(fragments.get(0), fragments.get(selectedId));
                        selectedId = 0;
                        break;
                    case R.id.navigation_bind:
                        showFragment(fragments.get(1), fragments.get(selectedId));
                        selectedId = 1;
                        break;
                    case R.id.navigation_find:
                        showFragment(fragments.get(2), fragments.get(selectedId));
                        selectedId = 2;
                        break;
                    case R.id.navigation_write:
                        client.onTagGJbLog = null;
                        client.onTagGJbOver = null;
                        showFragment(fragments.get(3), fragments.get(selectedId));
                        selectedId = 3;
                        break;
                    case R.id.navigation_setting:
                        SettingFragmentGJB settingFragmentGjb = (SettingFragmentGJB) fragments.get(4);
                        showFragment(settingFragmentGjb, fragments.get(selectedId));
                        settingFragmentGjb.initQuery();
                        selectedId = 4;
                        break;
                    default:
                        break;
                }
                return true;
            }
        });
    }

    private void loadTLFragments() {
        fragments.add(new ReadFragmentTL());
        fragments.add(new BindFragmentTL());
        fragments.add(new FindFragmentTL());
        fragments.add(new WriteFragmentTL());
        fragments.add(new SettingFragmentTL());
        FragmentManager manager = getSupportFragmentManager();
        FragmentTransaction transaction = manager.beginTransaction();
        for (Fragment fragment : fragments) {
            transaction.add(R.id.nav_host_fragment_activity_main, fragment, fragment.getClass().getName());
            if (!(fragment instanceof ReadFragmentTL)) {
                transaction.hide(fragment);
            }
        }
        transaction.commitAllowingStateLoss();
        navView.setOnItemSelectedListener(new BottomNavigationView.OnItemSelectedListener() {
            @SuppressLint("NonConstantResourceId")
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem menuItem) {
                switch (menuItem.getItemId()) {
                    case R.id.navigation_inventory:
                        showFragment(fragments.get(0), fragments.get(selectedId));
                        selectedId = 0;
                        break;
                    case R.id.navigation_bind:
                        showFragment(fragments.get(1), fragments.get(selectedId));
                        selectedId = 1;
                        break;
                    case R.id.navigation_find:
                        showFragment(fragments.get(2), fragments.get(selectedId));
                        selectedId = 2;
                        break;
                    case R.id.navigation_write:
                        client.onTagTLog = null;
                        client.onTagTLOver = null;
                        showFragment(fragments.get(3), fragments.get(selectedId));
                        selectedId = 3;
                        break;
                    case R.id.navigation_setting:
                        SettingFragmentTL settingFragmentTL = (SettingFragmentTL) fragments.get(4);
                        showFragment(settingFragmentTL, fragments.get(selectedId));
                        settingFragmentTL.initQuery();
                        selectedId = 4;
                        break;
                    default:
                        break;
                }
                return true;
            }
        });
    }

    //Fragment
    private void showFragment(Fragment show, Fragment hide) {
        bindImportMode = show == fragments.get(1);
        scannerToolsBar.setVisibility(show == fragments.get(2) ? View.GONE : View.VISIBLE);
        updateScanModeLabel();
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        if (show != hide) transaction.hide(hide).show(show).commitAllowingStateLoss();
    }

    private void init() {
        PowerUtil.power("1");
        int[] baudRateList = {460800, 115200};
        for (int i : baudRateList) {
            boolean b = openReader(i + "");
            Log.e("openReader", "openReader=>" + i);
            if (b) {
                break;
            }
        }
    }


    private boolean openReader(String baudRate) {
        if (client.openAndroidSerial("/dev/ttyS3:" + baudRate, 10)) {
            MsgBaseStop stop = new MsgBaseStop();
            client.sendSynMsg(stop);
            if (stop.getRtCode() == 0) {
                return stop.getRtCode() == 0;
            } else {
                client.close();
            }
        } else {
            SmartToast.showInCenter(R.string.toast_open_serial);
        }
        return false;
    }


    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        Log.e("===============", keyCode + "");
        if (keyCode == 619 && event.getRepeatCount() > 0) {
            return true;
        }
        if (selectedId == 0) {
            int tagProtocol = mmkv.decodeInt("set_tag_protocol", 0);
            switch (tagProtocol) {
                case 0:
                    ReadFragment6c readFragment6c = (ReadFragment6c) fragments.get(0);
                    readFragment6c.onKeyDown(keyCode);
                    break;
                case 1:
                    ReadFragment6b readFragment6b = (ReadFragment6b) fragments.get(0);
                    readFragment6b.onKeyDown(keyCode);
                    break;
                case 2:
                    ReadFragmentGB readFragmentGB = (ReadFragmentGB) fragments.get(0);
                    readFragmentGB.onKeyDown(keyCode);
                    break;
                case 3:
                    ReadFragmentGJB readFragmentGJB = (ReadFragmentGJB) fragments.get(0);
                    readFragmentGJB.onKeyDown(keyCode);
                    break;
                case 4:
                    ReadFragmentTL readFragmentTL = (ReadFragmentTL) fragments.get(0);
                    readFragmentTL.onKeyDown(keyCode);
                    break;
            }
            if (keyCode == 619) {
                return true;
            }
        } else if (selectedId == 2 && keyCode == 619) {
            int tagProtocol = mmkv.decodeInt("set_tag_protocol", 0);
            switch (tagProtocol) {
                case 0:
                    ((FindFragment6c) fragments.get(2)).findEvent();
                    break;
                case 1:
                    ((FindFragment6b) fragments.get(2)).findEvent();
                    break;
                case 2:
                    ((FindFragmentGB) fragments.get(2)).findEvent();
                    break;
                case 3:
                    ((FindFragmentGJB) fragments.get(2)).findEvent();
                    break;
                case 4:
                    ((FindFragmentTL) fragments.get(2)).findEvent();
                    break;
                default:
                    return super.onKeyDown(keyCode, event);
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private static final int TIME_INTERVAL = 2000; // # milliseconds, desired time passed between two back presses.
    private long mBackPressed;

    @Override
    public void onBackPressed() {
        if (mBackPressed + TIME_INTERVAL > System.currentTimeMillis()) {
            super.onBackPressed();
            finish();
            return;
        } else {
            Toast.show(getResources().getString(R.string.back_exit));
        }
        mBackPressed = System.currentTimeMillis();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Log.e("onDestroy", "main onDestroy");
//        PowerUtil.power("0");
//        client.close();


    }

}
