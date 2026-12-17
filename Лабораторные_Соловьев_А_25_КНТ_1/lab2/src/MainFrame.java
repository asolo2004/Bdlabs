import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class MainFrame extends JFrame {
    private final FileHashDB db = new FileHashDB();
    private final OrderTableModel tableModel = new OrderTableModel();
    private final JTable table = new JTable(tableModel);
    private final JLabel statusLabel = new JLabel("БД не открыта");

    private JButton addBtn, editBtn, searchBtn, refreshBtn;

    public MainFrame() {
        setTitle("Orders DB — файловая БД (Java + Swing + Hash Table)");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1200, 700);
        setLocationRelativeTo(null);

        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { doExit(); }
        });

        buildMenu();
        buildToolbar();

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(22);
        table.getTableHeader().setReorderingAllowed(false);

        add(new JScrollPane(table), BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);

        updateButtons();
    }

    private void buildMenu() {
        JMenuBar mb = new JMenuBar();

        JMenu file = new JMenu("Файл");
        file.add(mi("Создать БД...", this::doCreate));
        file.add(mi("Открыть БД...", this::doOpen));
        file.addSeparator();
        file.add(mi("Сохранить", this::doSave));
        file.add(mi("Закрыть", this::doClose));
        file.addSeparator();
        file.add(mi("Выход", this::doExit));
        mb.add(file);

        JMenu dbm = new JMenu("БД");
        dbm.add(mi("Очистить", this::doClear));
        dbm.add(mi("Удалить БД с диска...", this::doDelete));
        dbm.addSeparator();
        dbm.add(mi("Backup", this::doBackup));
        dbm.add(mi("Восстановить из backup", this::doRestore));
        dbm.addSeparator();
        dbm.add(mi("Экспорт в XLSX...", this::doExportXlsx));
        mb.add(dbm);

        JMenu rec = new JMenu("Записи");
        rec.add(mi("Добавить...", this::doAdd));
        rec.add(mi("Редактировать", this::doEdit));
        rec.add(mi("Поиск / Удаление...", this::doSearchDelete));
        rec.addSeparator();
        rec.add(mi("Показать все", this::doShowAll));
        mb.add(rec);

        setJMenuBar(mb);
    }

    private JMenuItem mi(String text, Runnable action) {
        JMenuItem it = new JMenuItem(text);
        it.addActionListener(e -> action.run());
        return it;
    }

    private void buildToolbar() {
        JToolBar tb = new JToolBar();
        tb.setFloatable(false);

        addBtn = new JButton("Добавить");
        addBtn.addActionListener(e -> doAdd());
        tb.add(addBtn);

        editBtn = new JButton("Редактировать");
        editBtn.addActionListener(e -> doEdit());
        tb.add(editBtn);

        searchBtn = new JButton("Поиск / Удаление");
        searchBtn.addActionListener(e -> doSearchDelete());
        tb.add(searchBtn);

        tb.addSeparator();

        refreshBtn = new JButton("Показать все");
        refreshBtn.addActionListener(e -> doShowAll());
        tb.add(refreshBtn);

        add(tb, BorderLayout.NORTH);
    }

    private void updateButtons() {
        boolean open = db.isOpen();
        addBtn.setEnabled(open);
        editBtn.setEnabled(open);
        searchBtn.setEnabled(open);
        refreshBtn.setEnabled(open);
        statusLabel.setText(open
                ? "БД: " + db.getDataPath() + " | записей: " + tableModel.getRowCount()
                : "БД не открыта");
    }

    // ==== FILE ====

    private void doCreate() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Создать новую БД");
        fc.setFileFilter(new FileNameExtensionFilter("Orders DB (*.db)", "db"));
        fc.setSelectedFile(new java.io.File("orders.db"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        Path path = fc.getSelectedFile().toPath();
        if (!path.toString().endsWith(".db")) path = Paths.get(path.toString() + ".db");

        try {
            if (Files.exists(path)) {
                int r = JOptionPane.showConfirmDialog(this,
                        "Файл уже существует. Перезаписать?", "Подтверждение",
                        JOptionPane.YES_NO_OPTION);
                if (r != JOptionPane.YES_OPTION) return;
            }
            db.create(path);
            tableModel.setRecords(new ArrayList<>());
            updateButtons();
        } catch (IOException ex) {
            showError("Ошибка создания: " + ex.getMessage());
        }
    }

    private void doOpen() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Открыть БД");
        fc.setFileFilter(new FileNameExtensionFilter("Orders DB (*.db)", "db"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        Path path = fc.getSelectedFile().toPath();
        try {
            db.open(path);
            reloadAll();
        } catch (IOException ex) {
            showError("Ошибка открытия: " + ex.getMessage());
        }
    }

    private void doSave() {
        if (!requireOpen()) return;
        try {
            db.save();
            showInfo("Файлы БД синхронизированы с диском");
        } catch (IOException ex) {
            showError("Ошибка сохранения: " + ex.getMessage());
        }
    }

    private void doClose() {
        if (!db.isOpen()) return;
        try {
            db.close();
            tableModel.setRecords(new ArrayList<>());
            updateButtons();
        } catch (IOException ex) {
            showError("Ошибка закрытия: " + ex.getMessage());
        }
    }

    private void doClear() {
        if (!requireOpen()) return;
        int r = JOptionPane.showConfirmDialog(this,
                "Очистить БД? Все записи будут удалены.", "Подтверждение",
                JOptionPane.YES_NO_OPTION);
        if (r != JOptionPane.YES_OPTION) return;
        try {
            db.clear();
            reloadAll();
        } catch (IOException ex) {
            showError("Ошибка: " + ex.getMessage());
        }
    }

    private void doDelete() {
        if (!requireOpen()) return;
        int r = JOptionPane.showConfirmDialog(this,
                "Удалить файлы БД с диска?", "Подтверждение",
                JOptionPane.YES_NO_OPTION);
        if (r != JOptionPane.YES_OPTION) return;
        try {
            db.delete();
            tableModel.setRecords(new ArrayList<>());
            updateButtons();
        } catch (IOException ex) {
            showError("Ошибка: " + ex.getMessage());
        }
    }

    private void doBackup() {
        if (!requireOpen()) return;
        try {
            db.backup();
            showInfo("Backup создан:\n" + db.getDataPath() + ".bak\n" +
                    db.getDataPath() + ".idx.bak");
        } catch (IOException ex) {
            showError("Ошибка backup: " + ex.getMessage());
        }
    }

    private void doRestore() {
        // Путь БД должен быть известен (после create/open/delete он не обнуляется)
        if (db.getDataPath() == null) {
            showError("Путь БД не задан. Сначала создайте или откройте БД " +
                    "(или укажите .bak вручную — см. расширенный вариант ниже).");
            return;
        }

        Path data = db.getDataPath();
        Path bakData = Paths.get(data.toString() + ".bak");
        Path bakIdx  = Paths.get(data.toString() + ".idx.bak");

        if (!Files.exists(bakData) || !Files.exists(bakIdx)) {
            showError("Backup-файлы не найдены:\n" + bakData + "\n" + bakIdx);
            return;
        }

        int r = JOptionPane.showConfirmDialog(this,
                "Восстановить БД из backup?\n" +
                        "Текущие файлы будут перезаписаны.\n" +
                        "Источник: " + bakData,
                "Подтверждение", JOptionPane.YES_NO_OPTION);
        if (r != JOptionPane.YES_OPTION) return;

        try {
            db.restore();          // close() → copy → open(dataPath) — сам откроет
            reloadAll();           // перечитать из файла + обновить статус
            updateButtons();       // кнопки "Добавить/Редактировать/..." снова активны
            showInfo("БД восстановлена из backup");
        } catch (IOException ex) {
            showError("Ошибка восстановления: " + ex.getMessage());
        }
    }

    private void doExportXlsx() {
        if (!requireOpen()) return;
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Экспорт в XLSX");
        fc.setFileFilter(new FileNameExtensionFilter("Excel (*.xlsx)", "xlsx"));
        fc.setSelectedFile(new java.io.File("orders.xlsx"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        Path path = fc.getSelectedFile().toPath();
        if (!path.toString().endsWith(".xlsx")) path = Paths.get(path.toString() + ".xlsx");

        try {
            List<OrderRecord> all = db.getAll();
            XlsxExporter.export(all, path);
            showInfo("Экспортировано записей: " + all.size() + "\n" + path);
        } catch (IOException ex) {
            showError("Ошибка экспорта: " + ex.getMessage());
        }
    }

    // ==== RECORDS ====

    private void doAdd() {
        if (!requireOpen()) return;
        AddEditDialog dlg = new AddEditDialog(this, null);
        dlg.setVisible(true);
        OrderRecord rec = dlg.getResult();
        if (rec == null) return;
        try {
            if (!db.insert(rec)) {
                showError("Заказ с ID=" + rec.orderId + " уже существует");
                return;
            }
            reloadAll();
        } catch (IOException ex) {
            showError("Ошибка: " + ex.getMessage());
        }
    }

    private void doEdit() {
        if (!requireOpen()) return;
        int row = table.getSelectedRow();
        if (row < 0) { showError("Выберите запись в таблице"); return; }
        OrderRecord rec = tableModel.getRecord(row);
        AddEditDialog dlg = new AddEditDialog(this, rec);
        dlg.setVisible(true);
        OrderRecord updated = dlg.getResult();
        if (updated == null) return;
        try {
            if (!db.update(updated)) {
                showError("Запись не найдена в файле");
                return;
            }
            reloadAll();
        } catch (IOException ex) {
            showError("Ошибка: " + ex.getMessage());
        }
    }

    private void doSearchDelete() {
        if (!requireOpen()) return;
        SearchDeleteDialog dlg = new SearchDeleteDialog(this);
        dlg.setVisible(true);
        String action = dlg.getAction();
        if (action == null) return;

        String field = dlg.getSelectedField();
        String value = dlg.getSelectedValue();

        try {
            if ("search".equals(action)) {
                List<OrderRecord> results = db.findByField(field, value);
                tableModel.setRecords(results);
                statusLabel.setText("Найдено: " + results.size() +
                        " (поле " + field + " = " + value + ")");
            } else {
                int r = JOptionPane.showConfirmDialog(this,
                        "Удалить записи с " + field + " = " + value + "?",
                        "Подтверждение", JOptionPane.YES_NO_OPTION);
                if (r != JOptionPane.YES_OPTION) return;
                int count = db.deleteByField(field, value);
                reloadAll();
                showInfo("Удалено записей: " + count);
            }
        } catch (IOException ex) {
            showError("Ошибка: " + ex.getMessage());
        }
    }

    private void doShowAll() {
        if (!requireOpen()) return;
        reloadAll();
    }

    private void reloadAll() {
        try {
            List<OrderRecord> all = db.getAll();
            tableModel.setRecords(all);
            updateButtons();
        } catch (IOException ex) {
            showError("Ошибка чтения: " + ex.getMessage());
        }
    }

    private boolean requireOpen() {
        if (!db.isOpen()) {
            showError("БД не открыта. Создайте или откройте БД.");
            return false;
        }
        return true;
    }

    private void doExit() {
        try { if (db.isOpen()) db.close(); } catch (IOException ignored) {}
        dispose();
        System.exit(0);
    }

    private void showError(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Ошибка", JOptionPane.ERROR_MESSAGE);
    }

    private void showInfo(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Информация", JOptionPane.INFORMATION_MESSAGE);
    }

    // ==== TABLE MODEL ====

    static class OrderTableModel extends AbstractTableModel {
        private final String[] columns = {"order_id", "order_date", "status", "amount", "is_paid"};
        private List<OrderRecord> records = new ArrayList<>();

        public void setRecords(List<OrderRecord> list) {
            this.records = new ArrayList<>(list);
            fireTableDataChanged();
        }

        public OrderRecord getRecord(int row) { return records.get(row); }

        @Override public int getRowCount() { return records.size(); }
        @Override public int getColumnCount() { return columns.length; }
        @Override public String getColumnName(int c) { return columns[c]; }

        @Override
        public Class<?> getColumnClass(int c) {
            switch (c) {
                case 0: case 1: return Integer.class;
                case 2: return String.class;
                case 3: return Double.class;
                case 4: return Boolean.class;
                default: return Object.class;
            }
        }

        @Override
        public Object getValueAt(int row, int col) {
            OrderRecord r = records.get(row);
            switch (col) {
                case 0: return r.orderId;
                case 1: return r.orderDate;
                case 2: return r.status;
                case 3: return r.amount;
                case 4: return r.isPaid;
                default: return null;
            }
        }
    }
}