package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.entity.AccountEntity
import com.example.data.entity.BudgetEntity
import com.example.data.entity.CategoryEntity
import com.example.data.entity.DebtEntity
import com.example.data.entity.GoalEntity
import com.example.data.entity.TransactionEntity
import com.example.service.gemini.GeminiPreferenceManager
import com.example.service.gemini.GeminiService
import com.example.ui.viewmodel.BudgetProgress
import com.example.ui.viewmodel.CategorySpending
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiFinancialContextTest {

    private fun createService(): GeminiService {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return GeminiService(GeminiPreferenceManager(context))
    }

    private fun category(name: String = "Продукты") = CategoryEntity(
        name = name,
        type = "EXPENSE",
        iconName = "shopping_cart",
        colorHex = "#000000"
    )

    @Test
    fun transactionNoteWithPercentSignIsPreserved() {
        val category = category()
        val context = createService().buildFinancialContext(
            accounts = listOf(
                AccountEntity(name = "Основной счёт", type = "DEBIT", balance = 100.0)
            ),
            categories = listOf(category),
            transactions = listOf(
                TransactionEntity(
                    type = "EXPENSE",
                    amount = 12.5,
                    accountId = 1L,
                    note = "5%продукты"
                )
            ),
            budgets = emptyList(),
            goals = emptyList(),
            debts = emptyList(),
            baseCurrency = "RUB",
            monthlyIncome = 1000.0,
            monthlyExpense = 100.0,
            categorySpendings = listOf(
                CategorySpending(category = category, totalAmount = 50.0, percentage = 50.0f)
            )
        )

        assertTrue(context.contains("5%продукты"))
    }

    @Test
    fun userDataIsNotInterpretedAsFormatDirectives() {
        val category = category("5%продукты")
        val account = AccountEntity(
            name = "10%счёт",
            type = "DEBIT",
            balance = 100.0,
            currency = "RUB%валюта"
        )
        val budget = BudgetProgress(
            budget = BudgetEntity(
                limitAmount = 100.0,
                periodMonth = "DEFAULT"
            ),
            category = category,
            spent = 50.0,
            limit = 100.0,
            percent = 0.5f,
            isOverBudget = false
        )
        val goal = GoalEntity(
            name = "20%цель",
            targetAmount = 1000.0,
            currentAmount = 100.0
        )
        val debt = DebtEntity(
            personName = "30%друг",
            amount = 50.0,
            isOwedToMe = true
        )

        val context = createService().buildFinancialContext(
            accounts = listOf(account),
            categories = listOf(category),
            transactions = emptyList(),
            budgets = listOf(budget),
            goals = listOf(goal),
            debts = listOf(debt),
            baseCurrency = "RUB%валюта",
            monthlyIncome = 1000.0,
            monthlyExpense = 100.0,
            categorySpendings = listOf(
                CategorySpending(category = category, totalAmount = 50.0, percentage = 50.0f)
            )
        )

        assertTrue(context.contains("10%счёт"))
        assertTrue(context.contains("5%продукты"))
        assertTrue(context.contains("20%цель"))
        assertTrue(context.contains("30%друг"))
        assertTrue(context.contains("RUB%валюта"))
    }
}
