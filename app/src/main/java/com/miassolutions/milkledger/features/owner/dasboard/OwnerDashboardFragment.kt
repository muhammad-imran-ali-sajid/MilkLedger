package com.miassolutions.milkledger.features.owner.dasboard


import android.net.Uri
import android.view.MenuItem
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.miassolutions.milkledger.R
import com.miassolutions.milkledger.core.pdf.PdfGenerator
import com.miassolutions.milkledger.core.pdf.PdfMapper
import com.miassolutions.milkledger.core.pdf.PdfReportModel
import com.miassolutions.milkledger.core.ui.BaseFragment
import com.miassolutions.milkledger.databinding.FragmentOwnerDashboardBinding
import com.miassolutions.milkledger.features.owner.domain.ProfitUiModel
import com.miassolutions.milkledger.utils.extensions.collectEffect
import com.miassolutions.milkledger.utils.extensions.collectFlow
import com.miassolutions.milkledger.utils.extensions.setBalanceWithColor
import com.miassolutions.milkledger.utils.extensions.toPrice
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class OwnerDashboardFragment : BaseFragment<FragmentOwnerDashboardBinding>(
    FragmentOwnerDashboardBinding::inflate
) {

    private val viewModel: OwnerViewModel by viewModels()

    @Inject
    lateinit var pdfGenerator: PdfGenerator
    private var currentPdfModel: PdfReportModel? = null
    private val adapter by lazy {
        OwnerTransactionAdapter { item ->
            if (item.isPersonalExpense) {
                showSnackbar(
                    "Update/Delete Prsnl exp in Expense tab",
                    actionText = "Open",
                    onAction = {
                        findNavController().navigate(R.id.expenseFragment)
                    })
            } else {
                val sheet = WithdrawCashBottomSheet.newInstance(
                    availableBalance = viewModel.uiState.value.dashboardData.retainedEarnings,
                    id = item.id,
                    amount = item.amount,
                    dateMillis = item.dateMillis,
                    note = item.note
                )

                sheet.show(childFragmentManager, "EditWithDrawSheet")
            }
        }
    }



    override fun onPdfUriCreated(uri: Uri) {
        val model = currentPdfModel ?: return
        lifecycleScope.launch {
            pdfGenerator.generatePdf(uri, model)
            showSnackbar(
                message = "Pdf Saved",
                actionText = "OPEN",
                duration = Snackbar.LENGTH_LONG
            ) {
                openPdf(uri)
            }
        }
    }

    private fun setupMenu() {
        setupMenuWithCustomView(R.menu.menu_my_wallet) { menu ->
            val item = menu.findItem(R.id.action_pdf) ?: return@setupMenuWithCustomView
            item.setOnMenuItemClickListener {
                viewModel.onEvent(OwnerUiEvent.OnGeneratePdfClicked)
                true
            }
        }
    }

    private fun generatePdfReport(initialRetained: Long, reportList: List<ProfitUiModel>) {
        val state = viewModel.currentState

        currentPdfModel = PdfMapper.mapProfitSheetPdf(
            dateRange = state.dateLabel,
            totalNetProfit = state.dashboardData.netProfit.toPrice(),
            totalWithDrawn = state.dashboardData.totalDrawings.toPrice(),
            list = reportList,           // ViewModel se aayi hui list
            initialRetained = initialRetained // ViewModel se aaya hua opening balance
        )

        createPdfLauncher.launch(currentPdfModel?.fileName ?: "Owner_Report.pdf")
    }

    override fun setupViews() {
        super.setupViews()
        setupMenu()
        // Setup RecyclerView
        binding.rvTransactions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@OwnerDashboardFragment.adapter
        }

        // 🔥 STEP 1: RESTORE STATE (ViewModel se purani date uthayen)
        val currentState = viewModel.uiState.value
        binding.dateFilterView.restoreFilterState(
            mode = currentState.filterMode,
            date = currentState.selectedDate
        )

        binding.dateFilterView.setup(childFragmentManager) { start, end, label ->

            // View se current properties uthayen
            val anchorDate = binding.dateFilterView.selectedDate
            val currentMode = binding.dateFilterView.currentMode

            // ViewModel ko bhejen
            viewModel.onEvent(
                OwnerUiEvent.OnDateFilterChanged(
                    start = start,
                    end = end,
                    label = label,
                    selectedDate = anchorDate, // 👈 New
                    mode = currentMode         // 👈 New
                )
            )
        }
    }

    override fun setupListeners() {
        super.setupListeners()

        binding.layoutProfit.setOnClickListener {
            viewModel.onEvent(OwnerUiEvent.OnNetProfitClicked)
        }

        // 1. Withdraw Button
        binding.btnWithdraw.setOnClickListener {
            viewModel.onEvent(OwnerUiEvent.OnWithdrawClicked)
        }

        // 2. Personal Expense Button (Short cut)
//        binding.btnWithdraw.setOnClickListener {
//            viewModel.onEvent(OwnerUiEvent.OnAddExpenseClicked)
//        }
    }

    override fun setupObservers() {
        super.setupObservers()

        // A. Observe State
        collectFlow(viewModel.uiState) { state ->
            if (binding.dateFilterView.selectedDate != state.selectedDate || binding.dateFilterView.currentMode != state.filterMode) {
                binding.dateFilterView.restoreFilterState(
                    mode = state.filterMode,
                    date = state.selectedDate
                )
            }

            val data = state.dashboardData

            // 1. Summary Card Update
            binding.tvTotalProfit.text = data.netProfit.toPrice()
            binding.tvTotalDrawings.text = data.totalDrawings.toPrice()
            binding.tvRetained.setBalanceWithColor(data.retainedEarnings)

            // 2. List Update
            adapter.submitList(data.transactions)

            // 3. Empty State
            val isEmpty = !state.isLoading && data.transactions.isEmpty()
            binding.tvEmpty.isVisible = isEmpty
            binding.rvTransactions.isVisible = !isEmpty
        }

        // B. Observe Effects
        collectEffect(viewModel.uiEffect) { effect ->
            when (effect) {
                is OwnerUiEffect.ShowSnackbar -> showSnackbar(effect.message)

                is OwnerUiEffect.OpenWithdrawSheet -> {
                    // Open Bottom Sheet with Available Balance and working date
                    val sheet = WithdrawCashBottomSheet.newInstance(
                        availableBalance = effect.availableBalance,
                        initialDateMillis = effect.dateMillis
                    )
                    // Note: Use childFragmentManager because sheet belongs to this fragment
                    sheet.show(childFragmentManager, "WithdrawSheet")
                }

                OwnerUiEffect.CloseWithdrawSheet -> {
                    // Try to find and dismiss if open
                    val sheet =
                        childFragmentManager.findFragmentByTag("WithdrawSheet") as? WithdrawCashBottomSheet
                    sheet?.dismiss()
                }

                OwnerUiEffect.NavigateToAddExpense -> {
                    // Navigate to Expense Form (Assuming Action exists in NavGraph)
                    // findNavController().navigate(OwnerDashboardFragmentDirections.actionOwnerToExpenseForm())
                    // Or explicit ID if action not defined yet:
                    // findNavController().navigate(R.id.expenseFormFragment)
                }

                is OwnerUiEffect.OpenProfitDetailsSheet -> {
                    val sheet = ProfitDetailsBottomSheet(effect.data)
                    sheet.show(childFragmentManager, ProfitDetailsBottomSheet.TAG)
                }

                is OwnerUiEffect.GeneratePdf -> {
                    // Yahan hum PDF banayenge
                    generatePdfReport(effect.initialRetained, effect.reportList)
                }
            }
        }
    }
}