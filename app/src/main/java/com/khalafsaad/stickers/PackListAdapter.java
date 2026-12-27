package com.khalafsaad.stickers;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.util.List;

class PackListAdapter extends BaseAdapter {

    private final Context context;
    private final List<Pack> packs;
    private final PackStore store;

    PackListAdapter(Context context, List<Pack> packs, PackStore store) {
        this.context = context;
        this.packs = packs;
        this.store = store;
    }

    @Override
    public int getCount() {
        return packs.size();
    }

    @Override
    public Object getItem(int position) {
        return packs.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(context).inflate(R.layout.item_pack, parent, false);
        }
        Pack pack = packs.get(position);
        TextView name = (TextView) view.findViewById(R.id.packName);
        TextView meta = (TextView) view.findViewById(R.id.packMeta);
        TextView badge = (TextView) view.findViewById(R.id.packBadge);
        ImageView icon = (ImageView) view.findViewById(R.id.trayIcon);

        name.setText(pack.name);
        String count = context.getString(R.string.stickers_count, pack.stickers.size());
        String kind = context.getString(pack.animated ? R.string.pack_animated : R.string.pack_static);
        if (pack.hasSound()) {
            meta.setText(context.getString(R.string.pack_meta_three, count, kind,
                    context.getString(R.string.pack_has_sound)));
        } else {
            meta.setText(context.getString(R.string.pack_meta, count, kind));
        }
        badge.setText(kind);

        File tray = new File(store.packDir(pack), pack.trayFile);
        Bitmap bitmap = StickerAdapter.decode(tray, 160);
        if (bitmap != null) {
            icon.setImageBitmap(bitmap);
        } else {
            icon.setImageDrawable(null);
        }
        return view;
    }
}
