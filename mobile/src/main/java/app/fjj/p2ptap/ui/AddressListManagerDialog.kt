package app.fjj.p2ptap.ui

import app.fjj.p2ptap.i18n.UiMessages

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import androidx.core.content.ContextCompat
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.fjj.p2ptap.R
import app.fjj.p2ptap.config.AppConfigManager
import app.fjj.p2ptap.config.splitPeerAddresses
import app.fjj.p2ptap.databinding.DialogAddressListManagerBinding
import app.fjj.p2ptap.databinding.ItemAddressCardBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

enum class AddressListType {
    BOOTSTRAP_PEERS,
    STATIC_PEERS,
    ADVERTISED_SUBNETS,
    ALLOWED_SUBNET_PEERS,
    DNS_SERVERS,
    STUN_SERVERS,
    TURN_SERVERS
}

class AddressListManagerDialog : BottomSheetDialogFragment() {

    companion object {
        const val TAG = "AddressListManagerDialog"
        private const val ARG_TYPE = "list_type"
        private const val ARG_ITEMS = "items"

        fun newInstance(
            type: AddressListType,
            currentItems: List<String>,
            onSave: (List<String>) -> Unit
        ): AddressListManagerDialog {
            val dialog = AddressListManagerDialog()
            dialog.arguments = Bundle().apply {
                putString(ARG_TYPE, type.name)
                putStringArrayList(ARG_ITEMS, ArrayList(currentItems))
            }
            dialog.onSaveCallback = onSave
            return dialog
        }
    }

    private var _binding: DialogAddressListManagerBinding? = null
    private val binding get() = _binding!!

    private var listType: AddressListType = AddressListType.BOOTSTRAP_PEERS
    private val items = mutableListOf<String>()
    private var onSaveCallback: ((List<String>) -> Unit)? = null
    private var isTextMode = false

    private lateinit var adapter: AddressAdapter

    private val qrScanLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents != null) {
            handleScannedContent(result.contents)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val typeStr = arguments?.getString(ARG_TYPE) ?: AddressListType.BOOTSTRAP_PEERS.name
        listType = AddressListType.valueOf(typeStr)
        arguments?.getStringArrayList(ARG_ITEMS)?.let {
            items.addAll(it.filter { s -> s.isNotBlank() })
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        return dialog
    }

    override fun onStart() {
        super.onStart()
        dialog?.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.let { bottomSheet ->
            val behavior = BottomSheetBehavior.from(bottomSheet)
            val displayMetrics = resources.displayMetrics
            val screenHeight = displayMetrics.heightPixels
            bottomSheet.layoutParams.height = (screenHeight * 0.75).toInt()
            behavior.peekHeight = (screenHeight * 0.75).toInt()
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogAddressListManagerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupTitle()
        setupRecyclerView()
        setupListeners()
        updateEmptyState()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun setupTitle() {
        val titleRes = when (listType) {
            AddressListType.BOOTSTRAP_PEERS -> R.string.dialog_manage_bootstrap
            AddressListType.STATIC_PEERS -> R.string.dialog_manage_static
            AddressListType.ADVERTISED_SUBNETS -> R.string.dialog_manage_subnets
            AddressListType.ALLOWED_SUBNET_PEERS -> R.string.dialog_manage_allowed_peers
            AddressListType.DNS_SERVERS -> R.string.dialog_manage_dns
            AddressListType.STUN_SERVERS -> R.string.dialog_manage_stun
            AddressListType.TURN_SERVERS -> R.string.dialog_manage_turn
        }
        binding.tvDialogTitle.text = getString(titleRes)
    }

    private fun setupRecyclerView() {
        adapter = AddressAdapter(
            items = items,
            onCopy = { addr ->
                val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("P2PTap Item", addr))
                Toast.makeText(requireContext(), getString(R.string.msg_copied_clipboard), Toast.LENGTH_SHORT).show()
            },
            onEdit = { index, addr ->
                showEditAddressDialog(index, addr)
            },
            onDelete = { index ->
                if (index in items.indices) {
                    items.removeAt(index)
                    adapter.notifyDataSetChanged()
                    updateEmptyState()
                    Toast.makeText(requireContext(), getString(R.string.msg_address_deleted), Toast.LENGTH_SHORT).show()
                }
            }
        )
        binding.rvAddresses.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAddresses.adapter = adapter
    }

    private fun setupListeners() {
        binding.ivClose.setOnClickListener {
            dismiss()
        }

        binding.btnCancel.setOnClickListener {
            dismiss()
        }

        binding.btnSaveList.setOnClickListener {
            if (isTextMode) {
                val raw = binding.etRawAddresses.text?.toString() ?: ""
                items.clear()
                items.addAll(parseAddressText(raw))
            }
            val result = try {
                if (isPeerAddressList()) AppConfigManager.normalizePeerAddresses(items.toList())
                else items.distinct()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), getString(R.string.config_invalid_fmt, UiMessages.describe(requireContext(), e)), Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            onSaveCallback?.invoke(result)
            dismiss()
        }

        binding.btnToggleMode.setOnClickListener {
            toggleMode()
        }

        binding.btnAddAddress.setOnClickListener {
            showAddAddressDialog()
        }

        binding.btnPasteClipboard.setOnClickListener {
            pasteFromClipboard()
        }

        binding.btnScanQr.setOnClickListener {
            val options = ScanOptions().apply {
                setPrompt(getString(R.string.title_scan_qr))
                setBeepEnabled(true)
                setBarcodeImageEnabled(false)
                setOrientationLocked(false)
            }
            qrScanLauncher.launch(options)
        }
    }

    private fun toggleMode() {
        isTextMode = !isTextMode
        if (isTextMode) {
            binding.layoutListMode.visibility = View.GONE
            binding.layoutTextMode.visibility = View.VISIBLE
            binding.etRawAddresses.setText(items.joinToString("\n"))
            binding.btnToggleMode.text = getString(R.string.btn_switch_list_mode)
            binding.btnToggleMode.setIconResource(R.drawable.ic_list)
        } else {
            val raw = binding.etRawAddresses.text?.toString() ?: ""
            items.clear()
            items.addAll(parseAddressText(raw))
            adapter.notifyDataSetChanged()
            updateEmptyState()

            binding.layoutTextMode.visibility = View.GONE
            binding.layoutListMode.visibility = View.VISIBLE
            binding.btnToggleMode.text = getString(R.string.btn_switch_text_mode)
            binding.btnToggleMode.setIconResource(R.drawable.ic_text)
        }
    }

    private fun updateEmptyState() {
        binding.layoutEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        binding.rvAddresses.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showAddAddressDialog() {
        val defaultHint = when (listType) {
            AddressListType.ALLOWED_SUBNET_PEERS -> getString(R.string.hint_allowed_peer_entry)
            AddressListType.DNS_SERVERS -> getString(R.string.hint_dns_entry)
            else -> getString(R.string.hint_input_address)
        }

        val editText = EditText(requireContext()).apply {
            hint = defaultHint
            textSize = 13f
            setPadding(40, 30, 40, 30)
            typeface = android.graphics.Typeface.MONOSPACE
        }

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.dialog_add_address_title)
            .setView(editText)
            .setPositiveButton(R.string.btn_add_address) { _, _ ->
                val text = editText.text.toString().trim()
                if (text.isNotBlank()) {
                    val newLines = parseAddressText(text, splitCommas = true)
                    items.addAll(newLines)
                    adapter.notifyDataSetChanged()
                    updateEmptyState()
                    Toast.makeText(requireContext(), getString(R.string.msg_address_added), Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.btn_cancel, null)
            .show()
    }

    private fun showEditAddressDialog(index: Int, currentAddress: String) {
        val editText = EditText(requireContext()).apply {
            setText(currentAddress)
            textSize = 13f
            setPadding(40, 30, 40, 30)
            typeface = android.graphics.Typeface.MONOSPACE
            setSelection(text.length)
        }

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.dialog_edit_address_title)
            .setView(editText)
            .setPositiveButton(R.string.btn_save) { _, _ ->
                val text = editText.text.toString().trim()
                if (text.isNotBlank() && index in items.indices) {
                    val replacements = if (isPeerAddressList()) splitPeerAddresses(text) else listOf(text)
                    items.removeAt(index)
                    items.addAll(index, replacements)
                    adapter.notifyDataSetChanged()
                    updateEmptyState()
                    Toast.makeText(requireContext(), getString(R.string.msg_address_updated), Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.btn_cancel, null)
            .show()
    }

    private fun pasteFromClipboard() {
        val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        if (clip != null && clip.itemCount > 0) {
            val text = clip.getItemAt(0).text?.toString()?.trim() ?: ""
            if (text.isNotBlank()) {
                val newLines = parseAddressText(text, splitCommas = true)
                items.addAll(newLines)
                adapter.notifyDataSetChanged()
                updateEmptyState()
                Toast.makeText(requireContext(), getString(R.string.msg_address_added), Toast.LENGTH_SHORT).show()
                return
            }
        }
        Toast.makeText(requireContext(), getString(R.string.msg_clipboard_empty), Toast.LENGTH_SHORT).show()
    }

    private fun parseAddressText(text: String, splitCommas: Boolean = false): List<String> = when {
        isPeerAddressList() -> splitPeerAddresses(text)
        splitCommas -> text.split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }
        else -> text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun handleScannedContent(raw: String) {
        val extractedAddrs = QrImportHelper.extractAddresses(raw)
        if (isPeerAddressList()) {
            try {
                if (extractedAddrs.isEmpty()) throw app.fjj.p2ptap.i18n.LocalizedException(R.string.config_peer_endpoint_required)
                items.addAll(AppConfigManager.normalizePeerAddresses(extractedAddrs).filterNot { it in items })
                adapter.notifyDataSetChanged()
                updateEmptyState()
                Toast.makeText(requireContext(), getString(R.string.msg_scan_success), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), getString(R.string.config_invalid_fmt, UiMessages.describe(requireContext(), e)), Toast.LENGTH_LONG).show()
            }
            return
        }
        if (extractedAddrs.isNotEmpty()) {
            if (listType == AddressListType.ALLOWED_SUBNET_PEERS) {
                // If scanned full multiaddr or payload, extract pure PeerID if possible
                val info = QrImportHelper.parse(raw)
                val pid = if (info != null && info.peerId.isNotBlank()) info.peerId else extractedAddrs.first()
                items.add(pid)
            } else {
                items.addAll(extractedAddrs)
            }
            adapter.notifyDataSetChanged()
            updateEmptyState()
            Toast.makeText(requireContext(), getString(R.string.msg_scan_success), Toast.LENGTH_SHORT).show()
        } else {
            items.add(raw.trim())
            adapter.notifyDataSetChanged()
            updateEmptyState()
            Toast.makeText(requireContext(), getString(R.string.msg_scan_success), Toast.LENGTH_SHORT).show()
        }
    }

    private fun isPeerAddressList() = listType == AddressListType.STATIC_PEERS || listType == AddressListType.BOOTSTRAP_PEERS

    inner class AddressAdapter(
        private val items: List<String>,
        private val onCopy: (String) -> Unit,
        private val onEdit: (Int, String) -> Unit,
        private val onDelete: (Int) -> Unit
    ) : RecyclerView.Adapter<AddressAdapter.ViewHolder>() {

        inner class ViewHolder(val binding: ItemAddressCardBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val b = ItemAddressCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ViewHolder(b)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val addr = items[position]
            val b = holder.binding

            b.tvIndex.text = "#" + (position + 1)
            b.tvAddress.text = addr

            val badge = detectProtocolBadge(addr)
            b.tvProtocolBadge.text = badge.first
            b.tvProtocolBadge.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), badge.second),
            )

            b.ivCopy.setOnClickListener { onCopy(addr) }
            b.ivEdit.setOnClickListener { onEdit(position, addr) }
            b.ivDelete.setOnClickListener { onDelete(position) }
        }

        override fun getItemCount(): Int = items.size

        private fun detectProtocolBadge(addr: String): Pair<String, Int> {
            val lower = addr.lowercase()
            return when {
                addr.trim() == "*" -> getString(R.string.protocol_all) to R.color.status_connected
                lower.contains("webtransport") -> "WebTransport" to R.color.brand_secondary
                lower.contains("quic-v1") || lower.contains("quic") -> "QUIC-v1" to R.color.brand_primary_dark
                lower.contains("webrtc") -> "WebRTC" to R.color.status_connected
                lower.contains("p2p-circuit") -> getString(R.string.protocol_relay) to R.color.badge_relay
                lower.contains("/tcp/") -> "TCP" to R.color.badge_tcp
                lower.contains("/udp/") -> "UDP" to R.color.badge_tcp
                lower.contains("turn:") -> "TURN" to R.color.badge_relay
                lower.contains("stun:") || lower.contains("/stun") -> "STUN" to R.color.badge_relay
                lower.contains("p2p/") && lower.contains("dnsaddr") -> "DNSADDR" to R.color.brand_secondary
                addr.trimStart().startsWith("12D3") || addr.trimStart().startsWith("Qm") -> getString(R.string.label_peer_id) to R.color.brand_secondary
                lower.contains("/ip6/") || lower.contains("::") -> "IPv6" to R.color.badge_ipv6
                lower.contains("/") && lower.contains(".") -> "CIDR" to R.color.badge_cidr
                else -> getString(R.string.protocol_endpoint) to R.color.brand_primary
            }
        }
    }
}
