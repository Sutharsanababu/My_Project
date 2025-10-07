package calculator;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.*;
import java.util.*;

public class Calculator {
    JTextField t;
    public Calculator() {
        JFrame f = new JFrame("Calculator📱");
        // use GridBagLayout on frame so child panel stays centered when resized/maximized
        f.setLayout(new GridBagLayout());

        // main panel keeps your old null layout and original bounds for components
        JPanel main = new JPanel(null);
        main.setPreferredSize(new Dimension(400, 500)); // original size preserved

        t = new JTextField();
        t.setBounds(65, 60, 250, 50);
        main.add(t);

        // ─── OPERATOR BUTTONS ────────────────────────────────────────────────────
        JButton add = new JButton("+");
        add.setBounds(57, 130, 45, 40);
        add.addActionListener(e -> t.setText(t.getText() + "+"));

        JButton sub = new JButton("-");
        sub.setBounds(112, 130, 45, 40);
        sub.addActionListener(e -> t.setText(t.getText() + "-"));

        JButton mul = new JButton("×");
        mul.setBounds(167, 130, 45, 40);
        mul.addActionListener(e -> t.setText(t.getText() + "×"));

        JButton div = new JButton("÷");
        div.setBounds(222, 130, 45, 40);
        div.addActionListener(e -> t.setText(t.getText() + "÷"));

        // ─── EQUALS BUTTON ───────────────────────────────────────────────────────
        JButton eql = new JButton("=");
        eql.setBounds(277, 130, 45, 40);
        eql.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                String expr = t.getText()
                               .replace("×", "*")
                               .replace("÷", "/");
                try {
                    double result = evaluate(expr);
                    // Print integer without .0
                    if (result == (long) result) {
                        t.setText(Long.toString((long) result));
                    } else {
                        t.setText(Double.toString(result));
                    }
                } catch (Exception ex) {
                    t.setText("Error");
                }
            }
        });

        // ─── OTHER SYMBOL BUTTONS ────────────────────────────────────────────────
        JButton br1 = new JButton("(");
        br1.setBounds(57, 190, 45, 40);
        br1.addActionListener(e -> t.setText(t.getText() + "("));

        JButton br2 = new JButton(")");
        br2.setBounds(112, 190, 45, 40);
        br2.addActionListener(e -> t.setText(t.getText() + ")"));

        JButton sq = new JButton("^");
        sq.setBounds(167, 190, 45, 40);
        sq.addActionListener(e -> t.setText(t.getText() + "^"));

        JButton per = new JButton("%");
        per.setBounds(222, 190, 45, 40);
        per.addActionListener(e -> t.setText(t.getText() + "%"));

        JButton dif = new JButton("~");
        dif.setBounds(277, 190, 45, 40);
        dif.addActionListener(e -> t.setText(t.getText() + "~"));

        JButton dot = new JButton(".");
        dot.setBounds(57, 250, 45, 40);
        dot.addActionListener(e -> t.setText(t.getText() + "."));

        // ─── NUMBER BUTTONS ──────────────────────────────────────────────────────
        JButton n1 = makeNumButton("1", 112, 250);
        JButton n2 = makeNumButton("2", 167, 250);
        JButton n3 = makeNumButton("3", 222, 250);
        JButton n4 = makeNumButton("4", 277, 250);
        JButton n5 = makeNumButton("5", 57, 310);
        JButton n6 = makeNumButton("6", 112, 310);
        JButton n7 = makeNumButton("7", 167, 310);
        JButton n8 = makeNumButton("8", 222, 310);
        JButton n9 = makeNumButton("9", 277, 310);
        JButton n0 = makeNumButton("0", 57, 370);

        JButton del = new JButton("Delete");
        del.setBounds(112, 370, 100, 40);
        del.addActionListener(e -> {
            String s = t.getText();
            if (!s.isEmpty()) t.setText(s.substring(0, s.length() - 1));
        });

        JButton cle = new JButton("Clear");
        cle.setBounds(223, 370, 100, 40);
        cle.addActionListener(e -> t.setText(""));

        // add all components to main panel (keeps their bounds)
        Component[] comps = {
            add, sub, mul, div, eql,
            br1, br2, sq, per, dif, dot,
            n1,n2,n3,n4,n5,n6,n7,n8,n9,n0,
            del, cle
        };
        for (Component c : comps) main.add(c);

        // add the main panel to frame (GridBagLayout on frame centers the main panel)
        f.add(main);

        // final frame settings
        f.pack();
        f.setLocationRelativeTo(null);
        f.setVisible(true);
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    }

    private JButton makeNumButton(String label, int x, int y) {
        JButton b = new JButton(label);
        b.setBounds(x, y, 45, 40);
        b.addActionListener(e -> t.setText(t.getText() + label));
        return b;
    }

    /** Evaluates an infix expression with (), + - * / ^, decimal, % as unary percent, ~ as difference. */
    private double evaluate(String expr) {
        java.util.List<String> tokens = tokenize(expr);
        java.util.List<String> rpn    = toRPN(tokens);
        Stack<Double> vals = new Stack<>();
        for (String tk : rpn) {
            if (isNumber(tk)) {
                vals.push(Double.parseDouble(tk));
            } else if (tk.equals("%")) {
                // Unary percent: 50% -> 0.5
                double v = vals.pop();
                vals.push(v / 100.0);
            } else {
                double b = vals.pop();
                double a = vals.isEmpty() ? 0 : vals.pop();
                switch (tk) {
                    case "+": vals.push(a + b); break;
                    case "-": vals.push(a - b); break;
                    case "*": vals.push(a * b); break;
                    case "/": vals.push(a / b); break;
                    case "^": vals.push(Math.pow(a, b)); break;
                    case "~": if(a<=b)vals.push(b - a);else if(a>b)vals.push(a-b); break;
                    default: throw new RuntimeException("Unknown op: " + tk);
                }
            }
        }
        return vals.pop();
    }

    private java.util.List<String> tokenize(String s) {
        java.util.List<String> out = new ArrayList<>();
        int i = 0, n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (Character.isDigit(c) || c == '.') {
                int j = i;
                while (j < n && (Character.isDigit(s.charAt(j)) || s.charAt(j) == '.')) j++;
                out.add(s.substring(i, j));
                i = j;
            } else if ("+-*/^()%~".indexOf(c) >= 0) {
                out.add(Character.toString(c));
                i++;
            } else {
                i++;
            }
        }
        return out;
    }
    private java.util.List<String> toRPN(java.util.List<String> tokens) {
        java.util.List<String> out = new ArrayList<>();
        Stack<String> ops = new Stack<>();
        Map<String, Integer> prec = new HashMap<>();
        prec.put("^", 4);
        prec.put("*", 3); prec.put("/", 3);
        prec.put("+", 2); prec.put("-", 2);
        prec.put("~", 2);  // same precedence as +/-

        for (String tk : tokens) {
            if (isNumber(tk)) {
                out.add(tk);
            } else if (tk.equals("(")) {
                ops.push(tk);
            } else if (tk.equals(")")) {
                while (!ops.isEmpty() && !ops.peek().equals("(")) {
                    out.add(ops.pop());
                }
                if (!ops.isEmpty()) ops.pop();
            } else {
                // operator
                while (!ops.isEmpty() && !ops.peek().equals("(")
                    && ((prec.getOrDefault(ops.peek(), 0) >= prec.getOrDefault(tk, 0))
                        && !tk.equals("^"))) {
                    out.add(ops.pop());
                }
                ops.push(tk);
            }
        }
        while (!ops.isEmpty()) {
            out.add(ops.pop());
        }
        return out;
    }
    private boolean isNumber(String s) {
        try {
            Double.parseDouble(s);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Calculator());
    }
}

