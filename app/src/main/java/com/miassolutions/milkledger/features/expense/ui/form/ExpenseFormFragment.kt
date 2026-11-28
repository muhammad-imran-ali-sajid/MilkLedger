package com.miassolutions.milkledger.features.expense.ui.form

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.miassolutions.milkledger.R
import com.miassolutions.milkledger.core.ui.BaseFragment
import com.miassolutions.milkledger.databinding.FragmentAddExpenseBinding
import com.miassolutions.milkledger.utils.extensions.collectEffect
import com.miassolutions.milkledger.utils.extensions.collectFlow
import com.miassolutions.milkledger.utils.extensions.openDatePicker
import com.miassolutions.milkledger.utils.extensions.toCompleteDateFormat
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ExpenseFormFragment :
    BaseFragment<FragmentAddExpenseBinding>(FragmentAddExpenseBinding::inflate) {

    private val viewModel: ExpenseFormViewModel by viewModels()
    private lateinit var personalExpenseAdapter: PersonalExpenseAdapter

    private fun setupPersonalExpenseRecycler() = with(binding) {
        personalExpenseAdapter = PersonalExpenseAdapter(
            onDraftChanged = { id, field, value ->
                viewModel.onEvent(
                    ExpenseFormUiEvent.OnPersonalDraftChanged(
                        id = id,
                        field = field,
                        value = value
                    )
                )
            },

            onCommit = { id ->
                viewModel.onEvent(
                    ExpenseFormUiEvent.OnPersonalCommit(id)
                )
            },

            onRemove = { id ->
                viewModel.onEvent(
                    ExpenseFormUiEvent.OnRemovedPersonalExpense(id)
                )
            },

            onSave = {
                viewModel.onEvent(
                    ExpenseFormUiEvent.OnSaveClicked
                )
            }
        )

        rvPersonalExpense.adapter = personalExpenseAdapter
        rvPersonalExpense.isNestedScrollingEnabled = false
    }

    override fun setupObservers() = with(binding) {
        super.setupObservers()

        collectFlow(viewModel.uiState) { state ->

            etDate.setTextIfChanged(
                state.date.toCompleteDateFormat()
            )
            tilDate.error = state.dateError

            etFuelAmount.setTextIfChanged(state.fuelAmount)
            tilFuelAmount.error = state.fuelError

            etVehicleAmount.setTextIfChanged(state.vehicleAmount)
            tilVehicleAmount.error = state.vehicleError

            etRefreshmentAmount.setTextIfChanged(state.refreshmentAmount)
            tilRefreshmentAmount.error = state.refreshmentError

            etOtherBusinessExpense.setTextIfChanged(state.otherBusiness)
            tilOtherBusinessExpense.error = state.otherBusinessError

            etNotes.setTextIfChanged(state.notes)

            // Update toolbar subtitle with live running total
            val subtitleText = if (state.totalExpense > 0) {
                "Total: Rs. ${state.totalExpense}"
            } else {
                null
            }
            (requireActivity() as? AppCompatActivity)?.supportActionBar?.subtitle = subtitleText

            btnSave.isEnabled = !state.isSaving

            personalExpenseAdapter.submitList(
                state.personalExpenses.toList()
            )
        }

        collectEffect(viewModel.uiEffect) { effect ->
            when (effect) {

                ExpenseFormUiEffect.ExpenseSaved -> {
                    findNavController().navigateUp()
                }

                ExpenseFormUiEffect.OpenDatePicker -> {
                    openDatePicker { date ->
                        viewModel.onEvent(
                            ExpenseFormUiEvent.OnDateSelected(date)
                        )
                    }
                }

                is ExpenseFormUiEffect.ShowSnackbar -> {
                    showSnackbar(effect.message)
                }
            }
        }
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        setupPersonalExpenseRecycler()
        setupKeyboardInsets()
        setupBackNavigationGuard()
    }

    override fun onDestroyView() {
        // Clear toolbar subtitle when leaving this screen
        (requireActivity() as? AppCompatActivity)?.supportActionBar?.subtitle = null

        // Restore default toolbar navigation
        val toolbar = requireActivity().findViewById<MaterialToolbar?>(R.id.toolbar)
        toolbar?.setNavigationOnClickListener {
            findNavController().navigateUp()
        }

        super.onDestroyView()
    }

    override fun setupListeners() = with(binding) {
        super.setupListeners()

        tilDate.setEndIconOnClickListener {
            viewModel.onEvent(ExpenseFormUiEvent.OnDateClick)
        }

        etDate.setOnClickListener {
            viewModel.onEvent(
                ExpenseFormUiEvent.OnDateClick
            )
        }

        etFuelAmount.doAfterTextChanged {
            viewModel.onEvent(
                ExpenseFormUiEvent.OnFuelChanged(
                    it.toString()
                )
            )
        }

        etVehicleAmount.doAfterTextChanged {
            viewModel.onEvent(
                ExpenseFormUiEvent.OnVehicleChanged(
                    it.toString()
                )
            )
        }

        etRefreshmentAmount.doAfterTextChanged {
            viewModel.onEvent(
                ExpenseFormUiEvent.OnRefreshmentChanged(
                    it.toString()
                )
            )
        }

        etOtherBusinessExpense.doAfterTextChanged {
            viewModel.onEvent(
                ExpenseFormUiEvent.OnOtherChanged(
                    it.toString()
                )
            )
        }

        // Action Next on Other: navigate to first personal item if present, no premature save
        etOtherBusinessExpense.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_NEXT) {
                if (rvPersonalExpense.adapter?.itemCount ?: 0 > 0) {
                    rvPersonalExpense.post {
                        rvPersonalExpense.getChildAt(0)
                            ?.findViewById<EditText>(R.id.etPersonalTitle)
                            ?.requestFocus()
                    }
                }
                false
            } else {
                false
            }
        }

        etNotes.doAfterTextChanged {
            viewModel.onEvent(
                ExpenseFormUiEvent.OnNotesChanged(
                    it.toString()
                )
            )
        }

        etNotes.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                viewModel.onEvent(ExpenseFormUiEvent.OnSaveClicked)
                true
            } else {
                false
            }
        }

        btnAddPersonal.setOnClickListener {
            viewModel.onEvent(
                ExpenseFormUiEvent.OnAddPersonalExpense
            )
        }

        btnSave.setOnClickListener {
            viewModel.onEvent(
                ExpenseFormUiEvent.OnSaveClicked
            )
        }
    }

    private fun handleBackNavigation() {
        if (viewModel.currentState.hasUnsavedChanges && !viewModel.currentState.isSaving) {
            showUnsavedChangesDialog {
                findNavController().navigateUp()
            }
        } else {
            findNavController().navigateUp()
        }
    }

    private fun setupBackNavigationGuard() {
        // Handle device hardware/gesture back press
        val backCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackNavigation()
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        // Handle Toolbar top-left navigation Up button (←)
        val toolbar = requireActivity().findViewById<MaterialToolbar?>(R.id.toolbar)
        toolbar?.setNavigationOnClickListener {
            handleBackNavigation()
        }
    }

    private fun showUnsavedChangesDialog(onDiscard: () -> Unit) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Unsaved Expenses")
            .setMessage("You have unsaved expense entries. Do you want to save them before leaving?")
            .setPositiveButton("Save") { _, _ ->
                viewModel.onEvent(ExpenseFormUiEvent.OnSaveClicked)
            }
            .setNegativeButton("Discard") { _, _ ->
                onDiscard()
            }
            .setNeutralButton("Keep Editing", null)
            .show()
    }

    private fun setupKeyboardInsets() {
        val initialPaddingBottom = binding.bottomBar.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomBar) { view, insets ->

            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            view.setPadding(
                view.paddingLeft,
                view.paddingTop,
                view.paddingRight,
                initialPaddingBottom +
                        if (imeVisible) ime.bottom else systemBars.bottom
            )

            insets
        }
    }

    private fun EditText.setTextIfChanged(value: String) {
        if (text.toString() == value) return

        setText(value)
        setSelection(text.length)
    }
}
