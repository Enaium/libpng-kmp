package cn.enaium.libpng.examples.encode.android;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.ScrollView;
import android.widget.TextView;

import cn.enaium.libpng.examples.encode.EncodeExample;

public class MainActivity extends Activity {
    private static final String TAG = "libpng-example";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String output;
        try {
            output = EncodeExample.INSTANCE.run();
        } catch (Throwable t) {
            output = "encode example failed: " + t;
            Log.e(TAG, "encode example failed", t);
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
