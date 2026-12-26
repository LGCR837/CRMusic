package com.crmusic.legacy;

import com.crmusic.legacy.util.Sdk;

import com.crmusic.legacy.util.ThemeColors;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;
import com.crmusic.legacy.util.ThemeManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;

import com.crmusic.legacy.util.CRDownloadManager;

import java.io.File;

public class FileListActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_filelist);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((com.crmusic.legacy.widget.TransitionButton) findViewById(R.id.btn_back)).setColorFilter(
                new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));

        loadFiles();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeManager.refreshIfChanged(this);
    }

    private void loadFiles() {
        if (com.crmusic.legacy.util.CRDownloadManager.needsWritePermission(this)) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 100);
            return;
        }
        showFiles();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == 100) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                showFiles();
            } else {
                new AlertDialog.Builder(this)
                    .setTitle("需要存储权限")
                    .setMessage("请在设置中手动开启存储权限，否则无法查看文件")
                    .setPositiveButton("去设置", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            Intent intent = new Intent("android.settings.APPLICATION_DETAILS_SETTINGS",
                                    Uri.parse("package:" + getPackageName()));
                            startActivity(intent);
                        }
                    })
                    .setNegativeButton("返回", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) { finish(); }
                    })
                    .setCancelable(false)
                    .show();
            }
        }
    }

    private void showFiles() {
        final File[] files = CRDownloadManager.listAllFiles(this);
        final TextView emptyText = (TextView) findViewById(R.id.empty_text);
        final ListView listView = (ListView) findViewById(R.id.file_list);

        if (files.length == 0) {
            listView.setVisibility(View.GONE);
            emptyText.setVisibility(View.VISIBLE);
            return;
        }

        listView.setAdapter(new BaseAdapter() {
            @Override
            public int getCount() { return files.length; }
            @Override
            public File getItem(int position) { return files[position]; }
            @Override
            public long getItemId(int position) { return position; }
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                if (convertView == null) {
                    convertView = getLayoutInflater().inflate(R.layout.item_file_list, parent, false);
                }
                File f = files[position];
                ((TextView) convertView.findViewById(R.id.file_name)).setText(f.getName());
                long size = f.length();
                String sizeStr;
                if (size < 1024) sizeStr = size + " B";
                else if (size < 1024 * 1024) sizeStr = (size / 1024) + " KB";
                else sizeStr = String.format("%.1f MB", size / 1048576.0);
                ((TextView) convertView.findViewById(R.id.file_size)).setText(sizeStr);
                return convertView;
            }
        });

        listView.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                File f = files[position];
                Intent intent = new Intent(Intent.ACTION_VIEW);

                if (Sdk.VER >= 24) {
                    intent.setDataAndType(
                            com.crmusic.legacy.util.ApkProvider.getUriForDownloadFile(f), "*/*");
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } else {
                    intent.setDataAndType(Uri.fromFile(f), "*/*");
                }
                try {
                    startActivity(intent);
                } catch (Exception e) {

                    Toast.makeText(FileListActivity.this, "没有可以打开该文件的应用",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
    }
}
