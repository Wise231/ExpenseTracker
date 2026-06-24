package com.example.expensetracker;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.expensetracker.adapters.TransactionAdapter;
import com.example.expensetracker.database.AppDatabase;
import com.example.expensetracker.database.TransactionDao;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private RecyclerView recyclerView;
    private TransactionAdapter adapter;
    private List<Transaction> transactions = new ArrayList<>();
    private TextView totalIncome, totalExpense, balance;
    private TransactionDao transactionDao;
    private ExecutorService executorService;
    private Handler mainHandler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Initialize thread handlers
        executorService = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());

        // Initialize database
        AppDatabase db = AppDatabase.getInstance(this);
        transactionDao = db.transactionDao();

        // Initialize views
        totalIncome = findViewById(R.id.totalIncome);
        totalExpense = findViewById(R.id.totalExpense);
        balance = findViewById(R.id.balance);

        // Setup RecyclerView
        recyclerView = findViewById(R.id.transactionsRecyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new TransactionAdapter(transactions, this::showDeleteConfirmation);
        recyclerView.setAdapter(adapter);

        // Add button listener
        findViewById(R.id.addTransactionBtn).setOnClickListener(v -> showAddDialog());

        // Load existing transactions (on background thread)
        loadTransactions();
    }

    private void loadTransactions() {
        // Run database query on background thread
        executorService.execute(() -> {
            // Load all transactions from database
            List<Transaction> allTransactions = transactionDao.getAllTransactions();

            // Calculate totals
            Double incomeTotal = transactionDao.getTotalIncome();
            Double expenseTotal = transactionDao.getTotalExpense();

            if (incomeTotal == null) incomeTotal = 0.0;
            if (expenseTotal == null) expenseTotal = 0.0;

            final double finalIncome = incomeTotal;
            final double finalExpense = expenseTotal;

            // Update UI on main thread
            mainHandler.post(() -> {
                transactions.clear();
                transactions.addAll(allTransactions);
                adapter.updateList(transactions);

                DecimalFormat df = new DecimalFormat("$0.00");
                totalIncome.setText(df.format(finalIncome));
                totalExpense.setText(df.format(finalExpense));
                balance.setText(df.format(finalIncome - finalExpense));
            });
        });
    }

    private void showAddDialog() {
        View view = getLayoutInflater().inflate(R.layout.dialog_add_transaction, null);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .create();

        // Setup category spinner
        Spinner categorySpinner = view.findViewById(R.id.categorySpinner);
        String[] categories = {"Food", "Transport", "Shopping", "Entertainment",
                "Bills", "Salary", "Investment", "Other"};
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, categories);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categorySpinner.setAdapter(spinnerAdapter);

        // Buttons
        view.findViewById(R.id.cancelBtn).setOnClickListener(v -> dialog.dismiss());

        view.findViewById(R.id.saveBtn).setOnClickListener(v -> {
            EditText titleInput = view.findViewById(R.id.titleInput);
            EditText amountInput = view.findViewById(R.id.amountInput);

            String title = titleInput.getText().toString().trim();
            String amountStr = amountInput.getText().toString().trim();

            // Validation
            if (title.isEmpty()) {
                Toast.makeText(this, "Please enter a title", Toast.LENGTH_SHORT).show();
                return;
            }
            if (amountStr.isEmpty()) {
                Toast.makeText(this, "Please enter an amount", Toast.LENGTH_SHORT).show();
                return;
            }

            // Get values
            String category = categorySpinner.getSelectedItem().toString();
            String type = ((RadioButton) view.findViewById(R.id.incomeRadio)).isChecked() ? "income" : "expense";
            double amount = Double.parseDouble(amountStr);

            // Create transaction
            Transaction transaction = new Transaction(title, amount, category, type);

            // Save to database in background thread
            executorService.execute(() -> {
                transactionDao.insert(transaction);
                mainHandler.post(() -> {
                    Toast.makeText(MainActivity.this, "Transaction added!", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    loadTransactions(); // Refresh list
                });
            });
        });

        dialog.show();
    }

    private void showDeleteConfirmation(Transaction transaction) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Transaction")
                .setMessage("Are you sure you want to delete this transaction?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    // Delete in background thread
                    executorService.execute(() -> {
                        transactionDao.delete(transaction);
                        mainHandler.post(() -> {
                            Toast.makeText(MainActivity.this, "Deleted", Toast.LENGTH_SHORT).show();
                            loadTransactions(); // Refresh list
                        });
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Clean up thread
        if (executorService != null) {
            executorService.shutdown();
        }
    }
}