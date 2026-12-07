package com.watchadb.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.TextView;

public class CalculatorActivity extends Activity {

    private TextView tvDisplay;
    private String currentInput = "0";
    private double firstOperand = 0;
    private String pendingOp = "";
    private boolean resetOnNextDigit = false;

    private static final String[] BUTTONS = {
            "7", "8", "9", "/",
            "4", "5", "6", "*",
            "1", "2", "3", "-",
            "C", "0", "=", "+"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_calculator);

        tvDisplay = findViewById(R.id.tvCalcDisplay);
        GridLayout grid = findViewById(R.id.calcGrid);

        for (int i = 0; i < BUTTONS.length; i++) {
            final String label = BUTTONS[i];
            Button btn = new Button(this);
            btn.setText(label);
            btn.setTextSize(16f);
            btn.setTextColor(Color.WHITE);
            btn.setBackgroundColor(isOperator(label) ? Color.parseColor("#FF9800") : Color.parseColor("#262626"));

            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = 0;
            params.columnSpec = GridLayout.spec(i % 4, 1f);
            params.rowSpec = GridLayout.spec(i / 4, 1f);
            params.setMargins(2, 2, 2, 2);
            btn.setLayoutParams(params);

            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onButtonPressed(label);
                }
            });
            grid.addView(btn);
        }
    }

    private boolean isOperator(String s) {
        return "/".equals(s) || "*".equals(s) || "-".equals(s) || "+".equals(s) || "=".equals(s);
    }

    private void onButtonPressed(String key) {
        if ("C".equals(key)) {
            currentInput = "0";
            firstOperand = 0;
            pendingOp = "";
            resetOnNextDigit = false;
        } else if ("0123456789".contains(key)) {
            if (resetOnNextDigit || "0".equals(currentInput)) {
                currentInput = key;
                resetOnNextDigit = false;
            } else {
                currentInput += key;
            }
        } else if ("=".equals(key)) {
            if (!pendingOp.isEmpty()) {
                double second = Double.parseDouble(currentInput);
                double res = calculate(firstOperand, second, pendingOp);
                currentInput = formatNumber(res);
                pendingOp = "";
                resetOnNextDigit = true;
            }
        } else {
            firstOperand = Double.parseDouble(currentInput);
            pendingOp = key;
            resetOnNextDigit = true;
        }
        tvDisplay.setText(currentInput);
    }

    private double calculate(double a, double b, String op) {
        switch (op) {
            case "+":
                return a + b;
            case "-":
                return a - b;
            case "*":
                return a * b;
            case "/":
                return b == 0 ? 0 : a / b;
            default:
                return b;
        }
    }

    private String formatNumber(double value) {
        if (value == (long) value) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }
}
