package cn.enaium.libpng.examples.decode.android;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.ScrollView;
import android.widget.TextView;

import cn.enaium.libpng.examples.decode.DecodeExample;

public class MainActivity extends Activity {
    private static final String TAG = "libpng-example";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String output;
        try {
            output = DecodeExample.INSTANCE.run();
        } catch (Throwable t) {
            output = "decode example failed: " + t;
            Log.e(TAG, "decode example failed", t);
        }
        Log.i(TAG, output);

        TextView text = new TextView(this);
        text.setText(output);
        text.setTextSize(12f);
        text.setPadding(32, 32, 32, 32);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        setContentView(scroll);
    }
}
