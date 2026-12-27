package com.khalafsaad.stickers;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.os.Build;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;

class StickerAdapter extends BaseAdapter {

    private final Context context;
    private final Pack pack;
    private final File dir;
    private final LruCache<String, Bitmap> cache;

    StickerAdapter(Context context, Pack pack, File dir) {
        this.context = context;
        this.pack = pack;
        this.dir = dir;
        this.cache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount();
            }
        };
    }

    @Override
    public int getCount() {
        return pack.stickers.size();
    }

    @Override
    public Object getItem(int position) {
        return pack.stickers.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(context).inflate(R.layout.item_sticker, parent, false);
        }
        Sticker sticker = pack.stickers.get(position);
        ImageView image = (ImageView) view.findViewById(R.id.stickerImage);
        TextView badge = (TextView) view.findViewById(R.id.soundBadge);
        badge.setVisibility(sticker.hasSound() ? View.VISIBLE : View.GONE);
        Bitmap bitmap = cache.get(sticker.fileName);
        if (bitmap == null) {
            bitmap = decode(new File(dir, sticker.fileName), 220);
            if (bitmap != null) cache.put(sticker.fileName, bitmap);
        }
        image.setImageBitmap(bitmap);
        return view;
    }

    static Bitmap decode(File file, int target) {
        if (file == null || !file.isFile()) return null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                ImageDecoder.Source source = ImageDecoder.createSource(file);
                return ImageDecoder.decodeBitmap(source,
                        new ImageDecoder.OnHeaderDecodedListener() {
                            @Override
                            public void onHeaderDecoded(ImageDecoder decoder,
                                                        ImageDecoder.ImageInfo info,
                                                        ImageDecoder.Source src) {
                                decoder.setTargetSize(target, target);
                            }
                        });
            } catch (Throwable ignored) {
                // fall through to BitmapFactory, e.g. for an animated file
            }
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            int sample = 1;
            while (bounds.outWidth > 0 && bounds.outWidth / (sample * 2) >= target) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (Throwable t) {
            return null;
        }
    }
}
