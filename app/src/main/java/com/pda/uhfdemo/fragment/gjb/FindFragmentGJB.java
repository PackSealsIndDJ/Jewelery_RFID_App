package com.pda.uhfdemo.fragment.gjb;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.gg.reader.api.dal.GClient;
import com.gg.reader.api.dal.HandlerTagEpcLog;
import com.gg.reader.api.dal.HandlerTagEpcOver;
import com.gg.reader.api.dal.HandlerTagGJbLog;
import com.gg.reader.api.dal.HandlerTagGJbOver;
import com.gg.reader.api.protocol.gx.EnumG;
import com.gg.reader.api.protocol.gx.LogBaseEpcInfo;
import com.gg.reader.api.protocol.gx.LogBaseEpcOver;
import com.gg.reader.api.protocol.gx.LogBaseGJbInfo;
import com.gg.reader.api.protocol.gx.LogBaseGJbOver;
import com.gg.reader.api.protocol.gx.MsgBaseInventoryEpc;
import com.gg.reader.api.protocol.gx.MsgBaseInventoryGJb;
import com.gg.reader.api.protocol.gx.MsgBaseStop;
import com.pda.uhfdemo.R;
import com.pda.uhfdemo.adapter.FindAdapter;
import com.pda.uhfdemo.entity.BindInfo;
import com.pda.uhfdemo.fragment.CsvExportFragment;
import com.pda.uhfdemo.utils.GlobalClient;
import com.pda.uhfdemo.utils.BindingStore;
import com.pda.uhfdemo.utils.RadarFeedback;
import com.pda.uhfdemo.utils.Toast;
import com.pda.uhfdemo.utils.VoiceUtils;
import com.pda.uhfdemo.view.RadarView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import butterknife.BindView;
import butterknife.ButterKnife;
import butterknife.OnClick;

public class FindFragmentGJB extends CsvExportFragment {


    @BindView(R.id.find_listview)
    RecyclerView findListView;
    @BindView(R.id.find_btn)
    Button findBtn;
    @BindView(R.id.find_export)
    Button findExportButton;
    @BindView(R.id.find_radar)
    RadarView radarView;
    @BindView(R.id.find_radar_target)
    TextView radarTarget;
    @BindView(R.id.find_radar_distance)
    TextView radarDistance;
    @BindView(R.id.find_radar_trend)
    TextView radarTrend;
    @BindView(R.id.find_radar_goods)
    TextView radarGoods;
    @BindView(R.id.find_radar_zone)
    TextView radarZone;
    @BindView(R.id.find_radar_signal)
    TextView radarSignal;
    @BindView(R.id.find_radar_found)
    TextView radarFound;
    @BindView(R.id.find_goods_counts)
    TextView goodsCounts;
    @BindView(R.id.find_radar_progress)
    ProgressBar radarProgress;
    private FindAdapter findAdapter;

    List<BindInfo> findInfoList = new ArrayList<>();
    LinkedHashMap<String, BindInfo> findMap = new LinkedHashMap<>();

    GClient client = GlobalClient.getClient();

    private final Map<String, Integer> signalById = new LinkedHashMap<>();
    private volatile boolean scanning;
    private volatile String targetId;
    private RadarFeedback radarFeedback;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean uiRefreshScheduled = new AtomicBoolean();


    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_find_gjb, container, false);
        ButterKnife.bind(this, view);
        radarFeedback = new RadarFeedback(requireContext());
        initAdapter();
        updateGoodsCounts();
        return view;
    }

    private void initAdapter() {
        findAdapter = new FindAdapter(findInfoList);
        LinearLayoutManager layoutManager = new LinearLayoutManager(getContext(), LinearLayoutManager.VERTICAL, false);
        layoutManager.setOrientation(LinearLayoutManager.VERTICAL);
        findListView.addItemDecoration(new DividerItemDecoration(getContext(), 1));
        findListView.setLayoutManager(layoutManager);
        findListView.setAdapter(findAdapter);
        findAdapter.setOnItemClickListener((adapter, view, position) -> {
            targetId = findInfoList.get(position).getEpc();
            findAdapter.setTargetId(targetId);
            radarView.reset();
            radarFeedback.reset();
            renderTarget();
        });
    }

    public void tagCallback() {
        client.onTagGJbLog = new HandlerTagGJbLog() {
            @Override
            public void log(String s, LogBaseGJbInfo logBaseGJbInfo) {
                if (logBaseGJbInfo.getResult() == 0) {
                    onTagDetected(logBaseGJbInfo.getEpc(), logBaseGJbInfo.getRssi());
                }
            }
        };
        client.onTagGJbOver = new HandlerTagGJbOver() {
            @Override
            public void log(String s, LogBaseGJbOver logBaseGJbOver) {

            }
        };
    }

    private void onTagDetected(String id, int rssi) {
        if (!scanning || id == null) return;
        boolean newlyFound;
        synchronized (findMap) {
            if (!scanning) return;
            BindInfo info = findMap.get(id);
            if (info == null) return;
            newlyFound = !getString(R.string.find_status_found).equals(info.getStatus());
            info.setStatus(getString(R.string.find_status_found));
            info.setRssi(rssi);
            info.incrementScanCount();
            info.setLastSeenMillis(System.currentTimeMillis());
            synchronized (signalById) {
                signalById.put(id, rssi);
            }
        }
        if (newlyFound) VoiceUtils.start();
        scheduleUiRefresh();
    }

    private void scheduleUiRefresh() {
        if (!uiRefreshScheduled.compareAndSet(false, true)) return;
        uiHandler.postDelayed(() -> {
            uiRefreshScheduled.set(false);
            if (getView() == null || findAdapter == null) return;
            findAdapter.notifyDataSetChanged();
            updateGoodsCounts();
            findExportButton.setEnabled(true);
            renderTarget();
        }, 100L);
    }

    private void updateGoodsCounts() {
        int found = 0;
        int total;
        synchronized (findMap) {
            total = findInfoList.size();
            for (BindInfo info : findInfoList) {
                if (getString(R.string.find_status_found).equals(info.getStatus())) {
                    found++;
                }
            }
        }
        goodsCounts.setText(getString(R.string.find_goods_counts, found, total - found, total));
    }

    private void prepareSearch() {
        scanning = false;
        synchronized (signalById) {
            signalById.clear();
        }
        synchronized (findMap) {
            findMap.clear();
            findInfoList.clear();
            for (BindInfo info : BindingStore.loadBindInfo()) {
                info.setStatus(getString(R.string.find_status_searching));
                findMap.put(info.getEpc(), info);
                findInfoList.add(info);
            }
        }
        findExportButton.setEnabled(false);
        updateGoodsCounts();
        targetId = findInfoList.isEmpty() ? null : findInfoList.get(0).getEpc();
        findAdapter.setTargetId(targetId);
        findAdapter.notifyDataSetChanged();
        radarView.reset();
        radarFeedback.reset();
        radarView.setScanning(true);
        renderTarget();
        scanning = true;
    }

    private void finishSearch() {
        scanning = false;
        radarView.setScanning(false);
        synchronized (findMap) {
            for (BindInfo info : findInfoList) {
                if (!getString(R.string.find_status_found).equals(info.getStatus())) {
                    info.setStatus(getString(R.string.find_status_missing));
                }
            }
        }
        updateGoodsCounts();
        if (findAdapter != null) findAdapter.notifyDataSetChanged();
        updateExportButton();
        renderTarget();
    }

    private void updateExportButton() {
        if (findExportButton == null) return;
        for (BindInfo info : findInfoList) {
            if (getString(R.string.find_status_found).equals(info.getStatus())
                    || getString(R.string.find_status_missing).equals(info.getStatus())) {
                findExportButton.setEnabled(true);
                return;
            }
        }
        findExportButton.setEnabled(false);
    }

    private void renderTarget() {
        if (radarView == null) return;
        if (targetId == null) {
            radarTarget.setText(getString(R.string.radar_select_target));
            radarView.reset();
            radarDistance.setText(getString(R.string.radar_distance_unknown));
            radarTrend.setText(getString(R.string.radar_waiting));
            radarGoods.setText(getString(R.string.radar_goods_name_unknown));
            radarZone.setText(getString(R.string.radar_waiting));
            radarSignal.setText(getString(R.string.radar_signal_unknown));
            radarProgress.setProgress(0);
            radarFound.setVisibility(View.GONE);
            return;
        }
        radarTarget.setText(getString(R.string.radar_target, targetId));
        BindInfo target;
        synchronized (findMap) {
            target = findMap.get(targetId);
        }
        radarGoods.setText(target == null || target.getName() == null || target.getName().trim().isEmpty()
                ? getString(R.string.radar_goods_name_unknown)
                : getString(R.string.radar_goods_name, target.getName()));
        Integer rssi;
        synchronized (signalById) {
            rssi = signalById.get(targetId);
        }
        if (rssi == null) {
            radarView.reset();
            radarDistance.setText(getString(R.string.radar_distance_unknown));
            radarTrend.setText(scanning
                    ? getString(R.string.find_status_searching)
                    : getString(R.string.find_status_missing));
            radarZone.setText(getString(R.string.radar_waiting));
            radarSignal.setText(getString(R.string.radar_signal_unknown));
            radarProgress.setProgress(0);
            radarFound.setVisibility(View.GONE);
            return;
        }
        radarView.setRssi(rssi);
        radarDistance.setText(radarView.getDistanceLabel());
        radarTrend.setText(radarView.getTrendLabel());
        radarZone.setText(radarView.getZoneLabel());
        radarSignal.setText(radarView.getSignalLabel());
        radarProgress.setProgress(radarView.getProgressPercent());
        radarFound.setVisibility(radarView.isTargetFound() ? View.VISIBLE : View.GONE);
        radarFeedback.update(radarView.getCurrentRssi(), scanning);
    }


    @OnClick(R.id.find_export)
    public void exportFindResults() {
        synchronized (findMap) {
            exportFindDataToCsv(findInfoList, getString(R.string.find_status_found),
                    getString(R.string.find_status_missing));
        }
    }

    @OnClick(R.id.find_btn)
    public void findEvent() {
        if (findBtn.getText().equals(getResources().getString(R.string.scan_btn))) {
            prepareSearch();
            tagCallback();
            client.sendUnsynMsg(new MsgBaseStop());
            MsgBaseInventoryGJb msg = new MsgBaseInventoryGJb();
            msg.setAntennaEnable(EnumG.AntennaNo_1);
            msg.setInventoryMode(EnumG.InventoryMode_Inventory);
            client.sendSynMsg(msg);
            if (msg.getRtCode() == 0) {
                findBtn.setText(getResources().getString(R.string.stop_btn));
            } else {
                finishSearch();
                Toast.show(getString(R.string.find_hint_1));
            }
        } else {
            MsgBaseStop msg = new MsgBaseStop();
            client.sendSynMsg(msg);
            if (msg.getRtCode() == 0) {
                findBtn.setText(getResources().getString(R.string.scan_btn));
                finishSearch();
            } else {
                Toast.show(getString(R.string.find_hint_2));
            }
        }

    }


    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (findBtn != null && !findBtn.getText().equals(getResources().getString(R.string.scan_btn))) {
            client.sendUnsynMsg(new MsgBaseStop());
            finishSearch();
            findBtn.setText(getResources().getString(R.string.scan_btn));
        }
    }

    @Override
    public void onDestroyView() {
        uiHandler.removeCallbacksAndMessages(null);
        uiRefreshScheduled.set(false);
        if (scanning) {
            client.sendUnsynMsg(new MsgBaseStop());
            finishSearch();
        }
        client.onTagGJbLog = null;
        client.onTagGJbOver = null;
        super.onDestroyView();
    }
}