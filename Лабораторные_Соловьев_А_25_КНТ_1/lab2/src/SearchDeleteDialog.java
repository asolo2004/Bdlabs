import javax.swing.*;
import java.awt.*;

public class SearchDeleteDialog extends JDialog {
    private final JComboBox<String> fieldCombo = new JComboBox<>(
            new String[]{"order_id", "order_date", "status", "amount", "is_paid"});
    private final JTextField valueField = new JTextField(20);

    private String action = null;
    private String selectedField;
    private String selectedValue;

    public SearchDeleteDialog(Frame owner) {
        super(owner, "Поиск / Удаление по полю", true);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0; gbc.gridy = 0;
        form.add(new JLabel("Поле:"), gbc);
        gbc.gridx = 1; form.add(fieldCombo, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        form.add(new JLabel("Значение:"), gbc);
        gbc.gridx = 1; form.add(valueField, gbc);

        JButton searchBtn = new JButton("Найти");
        JButton deleteBtn = new JButton("Удалить");
        JButton cancelBtn = new JButton("Отмена");

        searchBtn.addActionListener(e -> onAction("search"));
        deleteBtn.addActionListener(e -> onAction("delete"));
        cancelBtn.addActionListener(e -> dispose());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(searchBtn);
        buttons.add(deleteBtn);
        buttons.add(cancelBtn);

        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(owner);
    }

    private void onAction(String act) {
        selectedField = (String) fieldCombo.getSelectedItem();
        selectedValue = valueField.getText().trim();
        if (selectedValue.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Введите значение");
            return;
        }
        action = act;
        dispose();
    }

    public String getAction() { return action; }
    public String getSelectedField() { return selectedField; }
    public String getSelectedValue() { return selectedValue; }
}