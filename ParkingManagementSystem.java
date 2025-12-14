import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class ParkingManagementSystem {

    // ---------------- Files ----------------
    private static final Path VEHICLES_CSV = Paths.get("vehicles.csv");

    // ---------------- Models ----------------
    static class Vehicle {
        String id;
        String number;
        LocalDateTime entryTime;
        LocalDateTime exitTime;
        double fee;

        Vehicle(String id, String number, LocalDateTime entry) {
            this.id = id;
            this.number = number;
            this.entryTime = entry;
            this.exitTime = null;
            this.fee = 0;
        }
    }

    static class User {
        String username;
        String password;
        boolean isAdmin;
        User(String u, String p, boolean a) { username = u; password = p; isAdmin = a; }
    }

    // ---------------- Data ----------------
    private List<Vehicle> vehicles = new ArrayList<>();
    private Map<String, User> users = new HashMap<>();
    private User currentUser = null;

    private final int TOTAL_SLOTS = 10;
    private Vehicle[] parkingSlots = new Vehicle[TOTAL_SLOTS];

    // ---------------- Swing ----------------
    private JFrame frame;
    private CardLayout cards;
    private JPanel rootPanel;

    private JTextField loginUserField;
    private JPasswordField loginPassField;

    private DefaultTableModel historyModel;
    private JTable historyTable;

    private JPanel slotsPanel;

    private JTextField vehicleNumberField;

    private DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // ---------------- Constructor ----------------
    public ParkingManagementSystem() {
        loadVehicles();

        // Ensure admin exists
        users.put("admin", new User("admin","admin123",true));

        SwingUtilities.invokeLater(this::buildUI);
    }

    // ---------------- Persistence ----------------
    private void loadVehicles() {
        vehicles.clear();
        try {
            if (!Files.exists(VEHICLES_CSV)) return;
            List<String> lines = Files.readAllLines(VEHICLES_CSV, StandardCharsets.UTF_8);
            for (String ln : lines) {
                if (ln.trim().isEmpty()) continue;
                String[] p = ln.split(",", -1);
                if (p.length >= 4) {
                    String id = p[0];
                    String number = p[1];
                    LocalDateTime entry = LocalDateTime.parse(p[2]);
                    LocalDateTime exit = p[3].isEmpty() ? null : LocalDateTime.parse(p[3]);
                    double fee = p.length >=5 ? Double.parseDouble(p[4]) : 0;
                    Vehicle v = new Vehicle(id, number, entry);
                    v.exitTime = exit;
                    v.fee = fee;
                    vehicles.add(v);
                    if (exit == null) assignToSlot(v);
                }
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void saveVehicles() {
        try {
            List<String> lines = vehicles.stream()
                    .map(v -> v.id + "," + v.number + "," + v.entryTime + "," +
                            (v.exitTime == null ? "" : v.exitTime) + "," + v.fee)
                    .collect(Collectors.toList());
            Files.write(VEHICLES_CSV, lines, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch(Exception e) { e.printStackTrace(); }
    }

    // ---------------- UI ----------------
    private void buildUI() {
        frame = new JFrame("Parking Management System");
        frame.setSize(900,600);
        frame.setLocationRelativeTo(null);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        cards = new CardLayout();
        rootPanel = new JPanel(cards);

        rootPanel.add(buildLoginPanel(), "login");
        rootPanel.add(buildMainPanel(), "main");

        frame.setContentPane(rootPanel);
        frame.setVisible(true);

        cards.show(rootPanel,"login");
    }

    private JPanel buildLoginPanel() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(new EmptyBorder(50,150,50,150));

        JLabel title = new JLabel("<html><h1>Parking Management</h1></html>", SwingConstants.CENTER);
        p.add(title, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(5,5,5,5);

        g.gridx=0; g.gridy=0; form.add(new JLabel("Username:"), g);
        g.gridx=1; loginUserField = new JTextField(15); form.add(loginUserField,g);

        g.gridx=0; g.gridy=1; form.add(new JLabel("Password:"), g);
        g.gridx=1; loginPassField = new JPasswordField(15); form.add(loginPassField,g);

        g.gridx=1; g.gridy=2;
        JButton loginBtn = new JButton("Login");
        JButton guestBtn = new JButton("Continue as Guest");
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btns.add(guestBtn); btns.add(loginBtn);
        form.add(btns,g);

        p.add(form, BorderLayout.CENTER);

        loginBtn.addActionListener(e->doLogin());
        guestBtn.addActionListener(e->{ currentUser = new User("Guest","",false); cards.show(rootPanel,"main"); });

        return p;
    }

    private void doLogin() {
        String u = loginUserField.getText().trim();
        String pass = new String(loginPassField.getPassword());
        User user = users.get(u);
        if (user != null && user.password.equals(pass)) {
            currentUser = user;
            cards.show(rootPanel,"main");
        } else {
            JOptionPane.showMessageDialog(frame,"Invalid credentials");
        }
    }

    private JPanel buildMainPanel() {
        JPanel p = new JPanel(new BorderLayout());

        JMenuBar mb = new JMenuBar();
        JMenu file = new JMenu("File");
        JMenuItem logout = new JMenuItem("Logout");
        JMenuItem exit = new JMenuItem("Exit");
        file.add(logout); file.add(exit);
        mb.add(file);
        frame.setJMenuBar(mb);

        logout.addActionListener(e->{
            currentUser = null;
            loginUserField.setText("");
            loginPassField.setText("");
            cards.show(rootPanel,"login");
        });
        exit.addActionListener(e->System.exit(0));

        JTabbedPane tabs = new JTabbedPane();
        tabs.add("Parking", buildParkingTab());
        tabs.add("History", buildHistoryTab());
        tabs.add("Export CSV", buildExportTab());

        p.add(tabs, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildParkingTab() {
        JPanel p = new JPanel(new BorderLayout(10,10));
        p.setBorder(new EmptyBorder(10,10,10,10));

        slotsPanel = new JPanel(new GridLayout(2, TOTAL_SLOTS/2, 10,10));
        refreshSlotsPanel();
        p.add(slotsPanel, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(new JLabel("Vehicle Number:"));
        vehicleNumberField = new JTextField(12);
        bottom.add(vehicleNumberField);

        JButton parkBtn = new JButton("Park Vehicle");
        JButton exitBtn = new JButton("Exit Vehicle");
        bottom.add(parkBtn); bottom.add(exitBtn);

        parkBtn.addActionListener(e->parkVehicle());
        exitBtn.addActionListener(e->exitVehicle());

        p.add(bottom, BorderLayout.SOUTH);

        return p;
    }

    private JPanel buildHistoryTab() {
        JPanel p = new JPanel(new BorderLayout(10,10));
        historyModel = new DefaultTableModel(new Object[]{"ID","Number","Entry","Exit","Fee"},0) {
            public boolean isCellEditable(int r, int c){ return false; }
        };
        historyTable = new JTable(historyModel);
        reloadHistoryTable();
        p.add(new JScrollPane(historyTable), BorderLayout.CENTER);
        return p;
    }

    private JPanel buildExportTab() {
        JPanel p = new JPanel(new FlowLayout());
        JButton exportBtn = new JButton("Export Exited Vehicles to CSV");
        exportBtn.addActionListener(e->exportCSV());
        p.add(exportBtn);
        return p;
    }

    // ---------------- Actions ----------------
    private void parkVehicle() {
        String num = vehicleNumberField.getText().trim();
        if (num.isEmpty()) { JOptionPane.showMessageDialog(frame,"Enter vehicle number"); return; }

        int slot = -1;
        for (int i=0;i<TOTAL_SLOTS;i++) if (parkingSlots[i]==null) { slot=i; break; }
        if (slot==-1) { JOptionPane.showMessageDialog(frame,"No free slots"); return; }

        String id = "V"+(vehicles.size()+1);
        Vehicle v = new Vehicle(id,num,LocalDateTime.now());
        vehicles.add(v);
        assignToSlot(v);
        refreshSlotsPanel();
        reloadHistoryTable();
        saveVehicles();
        vehicleNumberField.setText("");
    }

    private void exitVehicle() {
        String num = vehicleNumberField.getText().trim();
        if (num.isEmpty()) { JOptionPane.showMessageDialog(frame,"Enter vehicle number"); return; }

        Optional<Vehicle> opt = vehicles.stream().filter(v->v.number.equals(num)&&v.exitTime==null).findFirst();
        if (!opt.isPresent()) { JOptionPane.showMessageDialog(frame,"Vehicle not found in parking"); return; }

        Vehicle v = opt.get();
        v.exitTime = LocalDateTime.now();
        v.fee = calculateFee(v.entryTime, v.exitTime);
        freeSlot(v);
        refreshSlotsPanel();
        reloadHistoryTable();
        saveVehicles();
        JOptionPane.showMessageDialog(frame,"Vehicle exited. Fee: "+v.fee);
        vehicleNumberField.setText("");
    }

    private double calculateFee(LocalDateTime in, LocalDateTime out) {
        long hours = java.time.Duration.between(in,out).toHours();
        if (hours==0) hours=1;
        return hours*50; // 50 per hour
    }

    private void assignToSlot(Vehicle v) {
        for (int i=0;i<TOTAL_SLOTS;i++) if (parkingSlots[i]==null) { parkingSlots[i]=v; return; }
    }

    private void freeSlot(Vehicle v) {
        for (int i=0;i<TOTAL_SLOTS;i++) if (parkingSlots[i]==v) { parkingSlots[i]=null; return; }
    }

    private void refreshSlotsPanel() {
        slotsPanel.removeAll();
        for (int i=0;i<TOTAL_SLOTS;i++) {
            JPanel slot = new JPanel();
            slot.setBorder(BorderFactory.createLineBorder(Color.black));
            slot.setBackground(parkingSlots[i]==null ? Color.green : Color.red);
            JLabel lbl = new JLabel("Slot "+(i+1));
            slot.add(lbl);
            slotsPanel.add(slot);
        }
        slotsPanel.revalidate();
        slotsPanel.repaint();
    }

    private void reloadHistoryTable() {
        historyModel.setRowCount(0);
        for (Vehicle v:vehicles) {
            historyModel.addRow(new Object[]{
                    v.id,v.number,v.entryTime.format(dtf),
                    v.exitTime==null?"":v.exitTime.format(dtf),
                    v.fee
            });
        }
    }

    private void exportCSV() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("exited_vehicles.csv"));
        if (fc.showSaveDialog(frame)==JFileChooser.APPROVE_OPTION) {
            Path out = fc.getSelectedFile().toPath();
            try {
                List<String> lines = new ArrayList<>();
                lines.add("ID,Number,Entry,Exit,Fee");
                for (Vehicle v:vehicles) if (v.exitTime!=null)
                    lines.add(v.id+","+v.number+","+v.entryTime+","+v.exitTime+","+v.fee);
                Files.write(out, lines, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                JOptionPane.showMessageDialog(frame,"CSV exported to "+out.toString());
            } catch(Exception e){ JOptionPane.showMessageDialog(frame,"Export failed: "+e.getMessage()); }
        }
    }

    // ---------------- Main ----------------
    public static void main(String[] args) {
        new ParkingManagementSystem();
    }
}
