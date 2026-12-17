import javax.swing.*;
import java.awt.*;
import java.nio.charset.StandardCharsets;

public class AddEditDialog extends JDialog {
    private final JTextField idField = new JTextField(15);
    private final JTextField dateField = new JTextField(15);
    private final JComboBox<String> statusCombo =
            new JComboBox<>(new String[]{"обработка", "доставка", "выполнен"});
    private final JTextField amountField = new JTextField(15);
    private final JCheckBox paidCheck = new JCheckBox("Оплачен");
    private OrderRecord result;

    public AddEditDialog(Frame owner, OrderRecord existing) {
        super(owner, existing == null ? "Добавить заказ" : "Редактировать заказ", true);
        statusCombo.setEditable(true);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;
        addRow(form, gbc, row++, "Order ID:", idField);
        addRow(form, gbc, row++, "Дата (YYYYMMDD):", dateField);
        addRow(form, gbc, row++, "Статус:", statusCombo);
        addRow(form, gbc, row++, "Сумма:", amountField);
        gbc.gridx = 1; gbc.gridy = row;
        form.add(paidCheck, gbc);

        if (existing != null) {
            idField.setText(String.valueOf(existing.orderId));
            idField.setEnabled(false); // PK неизменяем
            dateField.setText(String.valueOf(existing.orderDate));
            statusCombo.setSelectedItem(existing.status);
            amountField.setText(String.valueOf(existing.amount));
            paidCheck.setSelected(existing.isPaid);
        }

        JButton okBtn = new JButton("OK");
        JButton cancelBtn = new JButton("Отмена");
        okBtn.addActionListener(e -> onOk());
        cancelBtn.addActionListener(e -> { result = null; dispose(); });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(okBtn);
        buttons.add(cancelBtn);

        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(owner);
        getRootPane().setDefaultButton(okBtn);
    }

    private void addRow(JPanel p, GridBagConstraints gbc, int row, String label, Component field) {
        gbc.gridx = 0; gbc.gridy = row;
        p.add(new JLabel(label), gbc);
        gbc.gridx = 1;
        p.add(field, gbc);
    }

    private void onOk() {
        try {
            int id = Integer.parseInt(idField.getText().trim());
            if (id <= 0) { error("ID должен быть положительным"); return; }

            int date = Integer.parseInt(dateField.getText().trim());
            if (!isValidDate(date)) { error("Некорректная дата (YYYYMMDD)"); return; }

            String status = (String) statusCombo.getEditor().getItem();
            status = status == null ? "" : status.trim();
            if (status.getBytes(StandardCharsets.UTF_8).length > OrderRecord.STATUS_MAX_BYTES) {
                error("Статус слишком длинный (макс. 32 байта UTF-8)"); return;
            }

            double amount;
            try { amount = Double.parseDouble(amountField.getText().trim()); }
            catch (NumberFormatException ex) { error("Некорректная сумма"); return; }
            if (amount < 0) { error("Сумма должна быть >= 0"); return; }

            result = new OrderRecord(id, date, status, amount, paidCheck.isSelected());
            dispose();
        } catch (NumberFormatException ex) {
            error("Проверьте введённые числа");
        }
    }

    private static boolean isValidDate(int d) {
        if (d < 19000101 || d > 99991231) return false;
        int month = (d / 100) % 100;
        int day = d % 100;
        return month >= 1 && month <= 12 && day >= 1 && day <= 31;
    }

    private void error(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Ошибка", JOptionPane.ERROR_MESSAGE);
    }

    public OrderRecord getResult() { return result; }
}