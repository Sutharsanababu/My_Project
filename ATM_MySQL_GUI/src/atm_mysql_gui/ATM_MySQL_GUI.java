package atm_mysql_gui;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.sql.*;
import java.util.Vector;
//import java.util.*;

public class ATM_MySQL_GUI {
    // Change these to match your DB
    private static final String DB_URL = "jdbc:mysql://localhost:3306/ex";
    private static final String DB_USER = "root";
    private static final String DB_PASS = "Babu@123";

    // UI
    private JFrame frame;
    private JLabel lblAtmCash = new JLabel("ATM Cash: 0.00");
    private DefaultTableModel customersModel;
    private JTable customersTable;
    private Timer refreshTimer;

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeLater(() -> new ATM_MySQL_GUI().createAndShowGUI());
    }

    private void createAndShowGUI() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(null, "MySQL driver not found. Add Connector/J to classpath.");
            System.exit(1);
        }

        frame = new JFrame("ATM MySQL GUI");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(900, 600);
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        // Top toolbar
        JToolBar tb = new JToolBar();
        tb.setFloatable(false);
        JButton btnCreateTables = new JButton("Create Tables");
        JButton btnDropTables = new JButton("Drop Tables");
        JButton btnAlter = new JButton("Alter Tables (add phone)");
        JButton btnRefresh = new JButton("Refresh Now");
        tb.add(btnCreateTables); tb.add(btnDropTables); tb.add(btnAlter); tb.add(btnRefresh);
        root.add(tb, BorderLayout.NORTH);

        // Left controls: Admin / Customer actions
        JPanel left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setPreferredSize(new Dimension(260, 400));
        left.setBorder(BorderFactory.createTitledBorder("Actions"));

        JButton btnAdminLogin = new JButton("Admin Login");
        JButton btnAdminCreate = new JButton("Create Admin");
        JButton btnAdminList = new JButton("List Admins");
        JButton btnCustomerCreate = new JButton("Create Customer");
        JButton btnCustomerDelete = new JButton("Delete Customer");
        JButton btnCustomerList = new JButton("Refresh Customers Table");

        left.add(btnAdminLogin); left.add(Box.createRigidArea(new Dimension(0,6)));
        left.add(btnAdminCreate); left.add(Box.createRigidArea(new Dimension(0,6)));
        left.add(btnAdminList); left.add(Box.createRigidArea(new Dimension(0,12)));
        left.add(btnCustomerCreate); left.add(Box.createRigidArea(new Dimension(0,6)));
        left.add(btnCustomerDelete); left.add(Box.createRigidArea(new Dimension(0,6)));
        left.add(btnCustomerList); left.add(Box.createVerticalGlue());

        // Info panel
        JPanel info = new JPanel();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setBorder(BorderFactory.createTitledBorder("ATM Info"));
        lblAtmCash.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.add(lblAtmCash);

        left.add(info);

        root.add(left, BorderLayout.WEST);

        // Center: customers table
        customersModel = new DefaultTableModel(new String[]{"Customer ID", "Name", "PIN", "Balance"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
        customersTable = new JTable(customersModel);
        JScrollPane sp = new JScrollPane(customersTable);
        sp.setBorder(BorderFactory.createTitledBorder("Customers (real-time)"));
        root.add(sp, BorderLayout.CENTER);

        // Bottom: status and quick login
        JPanel bottom = new JPanel(new BorderLayout());
        JButton btnCustomerLogin = new JButton("Customer Login");
        bottom.add(btnCustomerLogin, BorderLayout.WEST);
        JLabel status = new JLabel("Ready");
        bottom.add(status, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);

        frame.setContentPane(root);
        frame.setVisible(true);

        // Wire up actions
        btnCreateTables.addActionListener(e -> runInBackground(this::ensureTablesExist, "Creating tables..."));
        btnDropTables.addActionListener(e -> dropTablesAction());
        btnAlter.addActionListener(e -> runInBackground(this::alterAddPhone, "Altering tables..."));
        btnRefresh.addActionListener(e -> refreshNow());

        btnAdminCreate.addActionListener(e -> showCreateAdminDialog());
        btnAdminLogin.addActionListener(e -> showAdminLoginDialog());
        btnAdminList.addActionListener(e -> listAdminsDialog());

        btnCustomerCreate.addActionListener(e -> showCreateCustomerDialog());
        btnCustomerDelete.addActionListener(e -> showDeleteCustomerDialog());
        btnCustomerList.addActionListener(e -> refreshNow());

        btnCustomerLogin.addActionListener(e -> showCustomerLoginDialog());

        // Start periodic refresh every 2 seconds
        refreshTimer = new Timer(2000, e -> refreshNow());
        refreshTimer.setRepeats(true);
        refreshTimer.start();

        // Ensure tables on startup
        runInBackground(this::ensureTablesExist, "Checking/creating tables...");
    }

    // ---------------- DB utilities ----------------
    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
    }

    private void runInBackground(Runnable task, String busyMessage) {
        SwingWorker<Void, Void> w = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                frame.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                try { task.run(); } catch (Exception ex) { showError(ex); }
                return null;
            }
            @Override
            protected void done() { frame.setCursor(Cursor.getDefaultCursor()); }
        };
        w.execute();
    }

    private void showError(Exception ex) {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "Error: " + ex.getMessage()));
    }

    // ---------------- Table management ----------------
    private void ensureTablesExist() {
        String createAdmins = "CREATE TABLE IF NOT EXISTS admins (admin_id VARCHAR(50) PRIMARY KEY, password VARCHAR(255))";
        String createCustomers = "CREATE TABLE IF NOT EXISTS customers (cus_id VARCHAR(50) PRIMARY KEY, name VARCHAR(100), pin INT, balance DOUBLE)";
        String createTransactions = "CREATE TABLE IF NOT EXISTS transactions (tx_id INT AUTO_INCREMENT PRIMARY KEY, cus_id VARCHAR(50), type VARCHAR(50), amount DOUBLE, related_id VARCHAR(50), tx_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)";
        String createAtm = "CREATE TABLE IF NOT EXISTS atm (id INT PRIMARY KEY, cash DOUBLE)";

        try (Connection c = getConnection(); Statement s = c.createStatement()) {
            s.execute(createAdmins);
            s.execute(createCustomers);
            s.execute(createTransactions);
            s.execute(createAtm);
            // ensure atm row exists
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO atm (id, cash) SELECT 1, 0 WHERE NOT EXISTS (SELECT 1 FROM atm WHERE id = 1)")) {
                ps.executeUpdate();
            }
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "Tables are present/created."));
        } catch (SQLException ex) {
            showError(ex);
        }
    }

    private void dropTablesAction() {
        int ok = JOptionPane.showConfirmDialog(frame, "Drop all ATM tables? This will delete all data.", "Confirm Drop", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;
        runInBackground(() -> {
            try (Connection c = getConnection(); Statement s = c.createStatement()) {
                s.execute("DROP TABLE IF EXISTS transactions");
                s.execute("DROP TABLE IF EXISTS customers");
                s.execute("DROP TABLE IF EXISTS admins");
                s.execute("DROP TABLE IF EXISTS atm");
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "All tables dropped."));
                // clear UI
                SwingUtilities.invokeLater(() -> {
                    customersModel.setRowCount(0);
                    lblAtmCash.setText("ATM Cash: 0.00");
                });
            } catch (SQLException ex) { showError(ex); }
        }, "Dropping tables...");
    }

    private void alterAddPhone() {
        // Example alter: add phone column to customers if missing (MySQL 8+ supports IF NOT EXISTS)
        try (Connection c = getConnection(); Statement s = c.createStatement()) {
            s.execute("ALTER TABLE customers ADD COLUMN IF NOT EXISTS phone VARCHAR(20)");
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "Alter complete: phone column added if it was missing."));
        } catch (SQLException ex) {
            showError(ex);
        }
    }

    // ---------------- Admin actions ----------------
    private void showCreateAdminDialog() {
        JTextField idField = new JTextField();
        JPasswordField passField = new JPasswordField();
        Object[] msg = {"Admin ID:", idField, "Password (min 6 chars):", passField};
        int res = JOptionPane.showConfirmDialog(frame, msg, "Create Admin", JOptionPane.OK_CANCEL_OPTION);
        if (res != JOptionPane.OK_OPTION) return;
        String id = idField.getText().trim();
        String pass = new String(passField.getPassword());
        if (id.isEmpty() || pass.length() < 6) { JOptionPane.showMessageDialog(frame, "Invalid input."); return; }
        runInBackground(() -> {
            try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("INSERT INTO admins (admin_id, password) VALUES (?, ?)") ) {
                ps.setString(1, id); ps.setString(2, pass); ps.executeUpdate();
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "Admin created."));
            } catch (SQLException ex) { showError(ex); }
        }, "Creating admin...");
    }

    private void listAdminsDialog() {
        runInBackground(() -> {
            Vector<String> ids = new Vector<>();
            try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT admin_id FROM admins") ; ResultSet rs = ps.executeQuery()) {
                while (rs.next()) ids.add(rs.getString(1));
            } catch (SQLException ex) { showError(ex); }
            SwingUtilities.invokeLater(() -> {
                JList<String> list = new JList<>(ids);
                JScrollPane sp = new JScrollPane(list);
                sp.setPreferredSize(new Dimension(300, 300));
                JOptionPane.showMessageDialog(frame, sp, "Admins", JOptionPane.PLAIN_MESSAGE);
            });
        }, "Listing admins...");
    }

    private void showAdminLoginDialog() {
        JTextField idField = new JTextField();
        JPasswordField passField = new JPasswordField();
        Object[] msg = {"Admin ID:", idField, "Password:", passField};
        int res = JOptionPane.showConfirmDialog(frame, msg, "Admin Login", JOptionPane.OK_CANCEL_OPTION);
        if (res != JOptionPane.OK_OPTION) return;
        String id = idField.getText().trim();
        String pass = new String(passField.getPassword());
        runInBackground(() -> {
            try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT password FROM admins WHERE admin_id = ?")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        String stored = rs.getString(1);
                        if (stored.equals(pass)) {
                            SwingUtilities.invokeLater(() -> showAdminDashboard(id));
                        } else {
                            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "Invalid credentials."));
                        }
                    } else SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "Admin not found."));
                }
            } catch (SQLException ex) { showError(ex); }
        }, "Admin login...");
    }

    private void showAdminDashboard(String adminId) {
        JDialog dlg = new JDialog(frame, "Admin - " + adminId, true);
        dlg.setSize(480, 420);
        dlg.setLocationRelativeTo(frame);
        JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setBorder(BorderFactory.createEmptyBorder(10,10,10,10));

        JButton addCashBtn = new JButton("Add Cash to ATM");
        JButton viewATMBalanceBtn = new JButton("View ATM Balance");
        JButton createCustomerBtn = new JButton("Create Customer");
        JButton viewCustomerBtn = new JButton("View Customer Statement");
        JButton deleteCustomerBtn = new JButton("Delete Customer");
        JButton closeBtn = new JButton("Logout");

        p.add(addCashBtn); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(viewATMBalanceBtn); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(createCustomerBtn); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(viewCustomerBtn); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(deleteCustomerBtn); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(closeBtn);

        addCashBtn.addActionListener(e -> adminAddCash(dlg));
        viewATMBalanceBtn.addActionListener(e -> adminViewAtmBalance(dlg));
        createCustomerBtn.addActionListener(e -> adminCreateCustomer(dlg));
        viewCustomerBtn.addActionListener(e -> adminViewCustomerStatement(dlg));
        deleteCustomerBtn.addActionListener(e -> adminDeleteCustomer(dlg));
        closeBtn.addActionListener(e -> dlg.dispose());

        dlg.setContentPane(p);
        dlg.setVisible(true);
    }

    private void adminAddCash(Component parent) {
        String s = JOptionPane.showInputDialog(parent, "Amount to add to ATM:");
        if (s == null) return;
        try {
            double amt = Double.parseDouble(s.trim());
            if (amt <= 0) throw new NumberFormatException();
            runInBackground(() -> {
                try (Connection c = getConnection()) {
                    try (PreparedStatement ps = c.prepareStatement("UPDATE atm SET cash = cash + ? WHERE id = 1")) {
                        ps.setDouble(1, amt); int upd = ps.executeUpdate();
                        if (upd == 0) {
                            try (PreparedStatement ins = c.prepareStatement("INSERT INTO atm (id,cash) VALUES (1, ?)")) { ins.setDouble(1, amt); ins.executeUpdate(); }
                        }
                    }
                    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "ATM cash updated."));
                    refreshNow();
                } catch (SQLException ex) { showError(ex); }
            }, "Adding ATM cash...");
        } catch (NumberFormatException ex) { JOptionPane.showMessageDialog(parent, "Invalid amount."); }
    }

    private void adminViewAtmBalance(Component parent) {
        runInBackground(() -> {
            try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT cash FROM atm WHERE id = 1"); ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    double cash = rs.getDouble(1);
                    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, String.format("ATM cash available: %.2f", cash)));
                } else SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "ATM has no cash row (0.00)."));
            } catch (SQLException ex) { showError(ex); }
        }, "Fetching ATM balance...");
    }

    private void adminCreateCustomer(Component parent) {
        JTextField idField = new JTextField(); JTextField nameField = new JTextField(); JPasswordField pinField = new JPasswordField(); JTextField depositField = new JTextField();
        Object[] msg = {"Customer ID:", idField, "Name:", nameField, "PIN (4 digits):", pinField, "Initial deposit:", depositField};
        int res = JOptionPane.showConfirmDialog(parent, msg, "Create Customer", JOptionPane.OK_CANCEL_OPTION);
        if (res != JOptionPane.OK_OPTION) return;
        String id = idField.getText().trim(); String name = nameField.getText().trim(); String pinS = new String(pinField.getPassword()); String depositS = depositField.getText().trim();
        if (id.isEmpty() || name.isEmpty() || pinS.length() != 4) { JOptionPane.showMessageDialog(parent, "Invalid input."); return; }
        try {
            int pin = Integer.parseInt(pinS); double deposit = Double.parseDouble(depositS);
            runInBackground(() -> {
                try (Connection c = getConnection()) {
                    c.setAutoCommit(false);
                    try (PreparedStatement ps = c.prepareStatement("INSERT INTO customers (cus_id, name, pin, balance) VALUES (?, ?, ?, ?)") ) {
                        ps.setString(1, id); ps.setString(2, name); ps.setInt(3, pin); ps.setDouble(4, deposit); ps.executeUpdate();
                    }
                    recordTransaction(id, "deposit", deposit, null);
                    c.commit();
                    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Customer created."));
                    refreshNow();
                } catch (SQLException ex) { showError(ex); }
            }, "Creating customer...");
        } catch (NumberFormatException ex) { JOptionPane.showMessageDialog(parent, "Invalid number input."); }
    }

    private void adminViewCustomerStatement(Component parent) {
        String id = JOptionPane.showInputDialog(parent, "Enter Customer ID to view:"); if (id == null || id.trim().isEmpty()) return; id = id.trim();
        if (!customerExists(id)) { JOptionPane.showMessageDialog(parent, "Customer not found."); return; }
        showStatementDialog(parent, id);
    }

    private void adminDeleteCustomer(Component parent) {
    String tmp = JOptionPane.showInputDialog(parent, "Enter Customer ID to delete:");
    if (tmp == null || tmp.trim().isEmpty()) return;
    final String id = tmp.trim();
    if (!customerExists(id)) { JOptionPane.showMessageDialog(parent, "Customer not found."); return; }
    int confirm = JOptionPane.showConfirmDialog(parent, "Really delete customer " + id + "? This will remove all transactions.", "Confirm", JOptionPane.YES_NO_OPTION);
    if (confirm != JOptionPane.YES_OPTION) return;
    runInBackground(() -> {
        try (Connection c = getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM transactions WHERE cus_id = ?")) { ps.setString(1, id); ps.executeUpdate(); }
            try (PreparedStatement ps2 = c.prepareStatement("DELETE FROM customers WHERE cus_id = ?")) { ps2.setString(1, id); ps2.executeUpdate(); }
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Customer deleted."));
            refreshNow();
        } catch (SQLException ex) { showError(ex); }
    }, "Deleting customer...");
}


    // ---------------- Customer actions ----------------
    private void showCustomerLoginDialog() {
        JTextField idField = new JTextField(); JPasswordField pinField = new JPasswordField();
        Object[] msg = {"Customer ID:", idField, "PIN:", pinField};
        int res = JOptionPane.showConfirmDialog(frame, msg, "Customer Login", JOptionPane.OK_CANCEL_OPTION);
        if (res != JOptionPane.OK_OPTION) return;
        String id = idField.getText().trim(); String pinS = new String(pinField.getPassword());
        try {
            int pin = Integer.parseInt(pinS);
            runInBackground(() -> {
                if (authenticateCustomer(id, pin)) SwingUtilities.invokeLater(() -> showCustomerDashboard(id));
                else SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "Invalid credentials."));
            }, "Authenticating...");
        } catch (NumberFormatException ex) { JOptionPane.showMessageDialog(frame, "Invalid PIN format."); }
    }

    private boolean authenticateCustomer(String id, int pin) {
        String sql = "SELECT pin FROM customers WHERE cus_id = ?";
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id); try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return rs.getInt(1) == pin; else return false; }
        } catch (SQLException ex) { return false; }
    }

    private void showCustomerDashboard(String cusId) {
        JDialog dlg = new JDialog(frame, "Customer - " + cusId, true);
        dlg.setSize(480,420); dlg.setLocationRelativeTo(frame);
        JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setBorder(BorderFactory.createEmptyBorder(10,10,10,10));

        JButton viewStatement = new JButton("View Statement");
        JButton checkBalance = new JButton("Check Balance");
        JButton depositBtn = new JButton("Deposit");
        JButton withdrawBtn = new JButton("Withdraw");
        JButton transferBtn = new JButton("Transfer");
        JButton changePinBtn = new JButton("Change PIN");
        JButton logoutBtn = new JButton("Logout");

        viewStatement.addActionListener(e -> showStatementDialog(dlg, cusId));
        checkBalance.addActionListener(e -> showCustomerBalance(dlg, cusId));
        depositBtn.addActionListener(e -> customerDeposit(dlg, cusId));
        withdrawBtn.addActionListener(e -> customerWithdraw(dlg, cusId));
        transferBtn.addActionListener(e -> customerTransfer(dlg, cusId));
        changePinBtn.addActionListener(e -> customerChangePin(dlg, cusId));
        logoutBtn.addActionListener(e -> dlg.dispose());

        p.add(viewStatement); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(checkBalance); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(depositBtn); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(withdrawBtn); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(transferBtn); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(changePinBtn); p.add(Box.createRigidArea(new Dimension(0,8)));
        p.add(logoutBtn);

        dlg.setContentPane(p); dlg.setVisible(true);
    }

    private void showCustomerBalance(Component parent, String cusId) {
        runInBackground(() -> {
            String sql = "SELECT balance, name FROM customers WHERE cus_id = ?";
            try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, cusId); try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        double bal = rs.getDouble("balance"); String name = rs.getString("name");
                        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, String.format("Customer: %s%nID: %s%nBalance: %.2f", name, cusId, bal)));
                    }
                }
            } catch (SQLException ex) { showError(ex); }
        }, "Fetching balance...");
    }

    private void customerDeposit(Component parent, String cusId) {
        String s = JOptionPane.showInputDialog(parent, "Enter deposit amount (100/200/500 denominations recommended):"); if (s == null) return;
        try {
            double amt = Double.parseDouble(s);
            if (amt <= 0) throw new NumberFormatException();
            runInBackground(() -> {
                try (Connection c = getConnection()) {
                    c.setAutoCommit(false);
                    try (PreparedStatement ps = c.prepareStatement("UPDATE customers SET balance = balance + ? WHERE cus_id = ?")) { ps.setDouble(1, amt); ps.setString(2, cusId); ps.executeUpdate(); }
                    recordTransaction(cusId, "deposit", amt, null);
                    c.commit();
                    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Deposit successful."));
                    refreshNow();
                } catch (SQLException ex) { showError(ex); }
            }, "Depositing...");
        } catch (NumberFormatException ex) { JOptionPane.showMessageDialog(parent, "Invalid amount."); }
    }

    private void customerWithdraw(Component parent, String cusId) {
        String s = JOptionPane.showInputDialog(parent, "Enter withdraw amount (100/200/500 denominations):"); if (s == null) return;
        try {
            double amt = Double.parseDouble(s); if (amt <= 0) throw new NumberFormatException();
            runInBackground(() -> {
                try (Connection c = getConnection()) {
                    c.setAutoCommit(false);
                    double currentBal;
                    try (PreparedStatement ps = c.prepareStatement("SELECT balance FROM customers WHERE cus_id = ? FOR UPDATE")) { ps.setString(1, cusId); try (ResultSet rs = ps.executeQuery()) { if (!rs.next()) { SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Customer not found.")); c.rollback(); return; } currentBal = rs.getDouble(1); } }
                    if (amt > currentBal) { SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Insufficient account balance.")); c.rollback(); return; }
                    double atmCash;
                    try (PreparedStatement ps = c.prepareStatement("SELECT cash FROM atm WHERE id = 1 FOR UPDATE")) { try (ResultSet rs = ps.executeQuery()) { if (rs.next()) atmCash = rs.getDouble(1); else atmCash = 0.0; } }
                    if (amt > atmCash) { SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "ATM does not have enough cash.")); c.rollback(); return; }
                    try (PreparedStatement ps = c.prepareStatement("UPDATE customers SET balance = balance - ? WHERE cus_id = ?")) { ps.setDouble(1, amt); ps.setString(2, cusId); ps.executeUpdate(); }
                    try (PreparedStatement ps = c.prepareStatement("UPDATE atm SET cash = cash - ? WHERE id = 1")) { ps.setDouble(1, amt); ps.executeUpdate(); }
                    recordTransaction(cusId, "withdraw", amt, null);
                    c.commit();
                    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Withdrawal successful."));
                    refreshNow();
                } catch (SQLException ex) { showError(ex); }
            }, "Withdrawing...");
        } catch (NumberFormatException ex) { JOptionPane.showMessageDialog(parent, "Invalid amount."); }
    }

    private void customerTransfer(Component parent, String cusId) {
        JTextField amountField = new JTextField(); JTextField targetField = new JTextField();
        Object[] msg = {"Amount:", amountField, "Target customer ID:", targetField};
        int res = JOptionPane.showConfirmDialog(parent, msg, "Transfer", JOptionPane.OK_CANCEL_OPTION);
        if (res != JOptionPane.OK_OPTION) return;
        try {
            double amt = Double.parseDouble(amountField.getText().trim()); String target = targetField.getText().trim(); if (amt <= 0) throw new NumberFormatException(); if (target.isEmpty()) { JOptionPane.showMessageDialog(parent, "Target ID empty."); return; }
            if (target.equals(cusId)) { JOptionPane.showMessageDialog(parent, "Cannot transfer to same account."); return; }
            runInBackground(() -> {
                try (Connection c = getConnection()) {
                    c.setAutoCommit(false);
                    double sourceBal;
                    try (PreparedStatement ps = c.prepareStatement("SELECT balance FROM customers WHERE cus_id = ? FOR UPDATE")) { ps.setString(1, cusId); try (ResultSet rs = ps.executeQuery()) { if (!rs.next()) { SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Source not found.")); c.rollback(); return; } sourceBal = rs.getDouble(1); } }
                    if (amt > sourceBal) { SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Insufficient balance.")); c.rollback(); return; }
                    boolean targetExists;
                    try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM customers WHERE cus_id = ?")) { ps.setString(1, target); try (ResultSet rs = ps.executeQuery()) { targetExists = rs.next(); } }
                    if (!targetExists) { SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Target not found.")); c.rollback(); return; }
                    try (PreparedStatement ps = c.prepareStatement("UPDATE customers SET balance = balance - ? WHERE cus_id = ?")) { ps.setDouble(1, amt); ps.setString(2, cusId); ps.executeUpdate(); }
                    try (PreparedStatement ps = c.prepareStatement("UPDATE customers SET balance = balance + ? WHERE cus_id = ?")) { ps.setDouble(1, amt); ps.setString(2, target); ps.executeUpdate(); }
                    try (PreparedStatement tx1 = c.prepareStatement("INSERT INTO transactions (cus_id, type, amount, related_id) VALUES (?, 'transfer_out', ?, ?)")) { tx1.setString(1, cusId); tx1.setDouble(2, amt); tx1.setString(3, target); tx1.executeUpdate(); }
                    try (PreparedStatement tx2 = c.prepareStatement("INSERT INTO transactions (cus_id, type, amount, related_id) VALUES (?, 'transfer_in', ?, ?)")) { tx2.setString(1, target); tx2.setDouble(2, amt); tx2.setString(3, cusId); tx2.executeUpdate(); }
                    c.commit();
                    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Transfer successful."));
                    refreshNow();
                } catch (SQLException ex) { showError(ex); }
            }, "Transferring...");
        } catch (NumberFormatException ex) { JOptionPane.showMessageDialog(parent, "Invalid amount."); }
    }

    private void customerChangePin(Component parent, String cusId) {
        JPasswordField oldPin = new JPasswordField(); JPasswordField newPin = new JPasswordField();
        Object[] msg = {"Old PIN:", oldPin, "New PIN (4 digits):", newPin};
        int res = JOptionPane.showConfirmDialog(parent, msg, "Change PIN", JOptionPane.OK_CANCEL_OPTION);
        if (res != JOptionPane.OK_OPTION) return;
        try {
            int oldP = Integer.parseInt(new String(oldPin.getPassword())); int newP = Integer.parseInt(new String(newPin.getPassword()));
            if (String.valueOf(newP).length() != 4) { JOptionPane.showMessageDialog(parent, "New PIN must be 4 digits."); return; }
            runInBackground(() -> {
                try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT pin FROM customers WHERE cus_id = ?")) {
                    ps.setString(1, cusId); try (ResultSet rs = ps.executeQuery()) { if (rs.next() && rs.getInt(1) == oldP) {
                        try (PreparedStatement upd = c.prepareStatement("UPDATE customers SET pin = ? WHERE cus_id = ?")) { upd.setInt(1, newP); upd.setString(2, cusId); upd.executeUpdate(); }
                        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "PIN changed."));
                    } else SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parent, "Old PIN incorrect.")); }
                } catch (SQLException ex) { showError(ex); }
            }, "Changing PIN...");
        } catch (NumberFormatException ex) { JOptionPane.showMessageDialog(parent, "Invalid PIN format."); }
    }

    // ---------------- Common utilities ----------------
    private boolean customerExists(String id) {
        String sql = "SELECT 1 FROM customers WHERE cus_id = ?";
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql)) { ps.setString(1, id); try (ResultSet rs = ps.executeQuery()) { return rs.next(); } }
        catch (SQLException ex) { return false; }
    }

    private void recordTransaction(String cusId, String type, double amount, String related) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("INSERT INTO transactions (cus_id, type, amount, related_id) VALUES (?, ?, ?, ?)") ) {
            ps.setString(1, cusId); ps.setString(2, type); ps.setDouble(3, amount); ps.setString(4, related); ps.executeUpdate();
        }
    }

    private void showStatementDialog(Component parent, String cusId) {
        JDialog dlg = new JDialog(frame, "Statement - " + cusId, true);
        dlg.setSize(700, 400); dlg.setLocationRelativeTo(parent);

        String[] col = { "Tx ID", "Type", "Amount", "Related", "Time" };
        Vector<String> columnNames = new Vector<>();
        for (String c : col) columnNames.add(c);
        Vector<Vector<Object>> data = new Vector<>();

        String sql = "SELECT tx_id, type, amount, related_id, tx_time FROM transactions WHERE cus_id = ? ORDER BY tx_time DESC";
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, cusId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Vector<Object> row = new Vector<>();
                    row.add(rs.getInt("tx_id"));
                    row.add(rs.getString("type"));
                    row.add(rs.getDouble("amount"));
                    row.add(rs.getString("related_id"));
                    row.add(rs.getTimestamp("tx_time"));
                    data.add(row);
                }
            }
        } catch (SQLException ex) { showError(ex); return; }

        JTable table = new JTable(data, columnNames);
        JScrollPane sp = new JScrollPane(table);
        dlg.add(sp);
        dlg.setVisible(true);
    }

    // ---------------- Realtime refresh ----------------
    private void refreshNow() {
        runInBackground(() -> {
            // refresh customers table
            Vector<Vector<Object>> rows = new Vector<>();
            try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT cus_id, name, pin, balance FROM customers") ; ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Vector<Object> r = new Vector<>(); r.add(rs.getString("cus_id")); r.add(rs.getString("name")); r.add(rs.getInt("pin")); r.add(rs.getDouble("balance")); rows.add(r);
                }
            } catch (SQLException ex) { showError(ex); }
            // update table model on EDT
            SwingUtilities.invokeLater(() -> {
                customersModel.setRowCount(0);
                for (Vector<Object> r : rows) customersModel.addRow(r.toArray());
            });

            // refresh atm cash
            try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT cash FROM atm WHERE id = 1")) {
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        double cash = rs.getDouble(1);
                        SwingUtilities.invokeLater(() -> lblAtmCash.setText(String.format("ATM Cash: %.2f", cash)));
                    } else SwingUtilities.invokeLater(() -> lblAtmCash.setText("ATM Cash: 0.00"));
                }
            } catch (SQLException ex) { showError(ex); }
        }, "Refreshing data...");
    }

    private void showCreateCustomerDialog() {
        JTextField idField = new JTextField(); JTextField nameField = new JTextField(); JPasswordField pinField = new JPasswordField(); JTextField depositField = new JTextField();
        Object[] msg = {"Customer ID:", idField, "Name:", nameField, "PIN (4 digits):", pinField, "Initial deposit:", depositField};
        int res = JOptionPane.showConfirmDialog(frame, msg, "Create Customer", JOptionPane.OK_CANCEL_OPTION);
        if (res != JOptionPane.OK_OPTION) return;
        String id = idField.getText().trim(); String name = nameField.getText().trim(); String pinS = new String(pinField.getPassword()); String depositS = depositField.getText().trim();
        if (id.isEmpty() || name.isEmpty() || pinS.length() != 4) { JOptionPane.showMessageDialog(frame, "Invalid input."); return; }
        try { int pin = Integer.parseInt(pinS); double deposit = Double.parseDouble(depositS);
            runInBackground(() -> {
                try (Connection c = getConnection()) {
                    try (PreparedStatement ps = c.prepareStatement("INSERT INTO customers (cus_id, name, pin, balance) VALUES (?, ?, ?, ?)") ) { ps.setString(1, id); ps.setString(2, name); ps.setInt(3, pin); ps.setDouble(4, deposit); ps.executeUpdate(); }
                    recordTransaction(id, "deposit", deposit, null);
                    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "Customer created."));
                    refreshNow();
                } catch (SQLException ex) { showError(ex); }
            }, "Creating customer...");
        } catch (NumberFormatException ex) { JOptionPane.showMessageDialog(frame, "Invalid number input."); }
    }

    private void showDeleteCustomerDialog() {
    String tmp = JOptionPane.showInputDialog(frame, "Enter Customer ID to delete:");
    if (tmp == null || tmp.trim().isEmpty()) return;
    final String id = tmp.trim();
    if (!customerExists(id)) { JOptionPane.showMessageDialog(frame, "Customer not found."); return; }
    int confirm = JOptionPane.showConfirmDialog(frame, "Really delete customer " + id + "?", "Confirm", JOptionPane.YES_NO_OPTION);
    if (confirm != JOptionPane.YES_OPTION) return;
    runInBackground(() -> {
        try (Connection c = getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM transactions WHERE cus_id = ?")) { ps.setString(1, id); ps.executeUpdate(); }
            try (PreparedStatement ps2 = c.prepareStatement("DELETE FROM customers WHERE cus_id = ?")) { ps2.setString(1, id); ps2.executeUpdate(); }
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, "Customer deleted."));
            refreshNow();
        } catch (SQLException ex) { showError(ex); }
    }, "Deleting customer...");
}

}

