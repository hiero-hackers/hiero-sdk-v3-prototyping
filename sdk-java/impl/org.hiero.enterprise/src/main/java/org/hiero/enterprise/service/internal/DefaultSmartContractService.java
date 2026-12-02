package org.hiero.enterprise.service.internal;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import org.hiero.common.Page;
import org.hiero.consensusnode.transactions.ContractFunctionResult;
import org.hiero.consensusnode.transactions.Record;
import org.hiero.consensusnode.transactions.contracts.ContractCreateReceipt;
import org.hiero.consensusnode.transactions.contracts.ContractCreateTransaction;
import org.hiero.consensusnode.transactions.contracts.ContractExecuteReceipt;
import org.hiero.consensusnode.transactions.contracts.ContractExecuteTransaction;
import org.hiero.enterprise.service.ServiceException;
import org.hiero.enterprise.service.contract.Contract;
import org.hiero.enterprise.service.contract.ContractCallResult;
import org.hiero.enterprise.service.contract.ContractCreateParams;
import org.hiero.enterprise.service.contract.ContractExecuteResult;
import org.hiero.enterprise.service.contract.SmartContractService;
import org.hiero.enterprise.service.contract.SmartContractServiceConfig;
import org.hiero.evm.AbiFunction;
import org.hiero.evm.AbiTuple;
import org.hiero.evm.AbiValue;
import org.hiero.evm.EvmAddress;
import org.hiero.ledger.Address;
import org.hiero.ledger.ContractId;
import org.hiero.mirrornode.contract.ContractCallRequest;
import org.jspecify.annotations.Nullable;

/// The `SmartContractService` of a session. Arguments are encoded and results decoded with the ABI types of
/// `org.hiero.evm`. `createContract…` and `executeFunction` execute a `ContractCreateTransaction` resp. a
/// `ContractExecuteTransaction` with the operator of the session, with the gas of the parameters or the default gas of
/// the service (rule default-gas of `service-contract.md`). Calls without a transaction, gas estimates and the
/// lookups are sent to the Mirror Node.
public final class DefaultSmartContractService extends SmartContractService {

    private final DefaultSession session;

    private final SmartContractServiceConfig config;

    /// Creates the service of a session.
    ///
    /// @param session the session
    /// @param config  the settings of the service
    public DefaultSmartContractService(final DefaultSession session, final SmartContractServiceConfig config) {
        this.session = Objects.requireNonNull(session, "session must not be null");
        this.config = Objects.requireNonNull(config, "config must not be null");
    }

    @Override
    public Contract createContract(final Address fileId, final AbiValue... constructorArguments) {
        Objects.requireNonNull(fileId, "fileId must not be null");
        return createContract(fileId, ContractCreateParams.builder().constructorArguments(arguments(constructorArguments))
                .build());
    }

    @Override
    public Contract createContract(final byte[] contents, final AbiValue... constructorArguments) {
        Objects.requireNonNull(contents, "contents must not be null");
        return createContract(contents, ContractCreateParams.builder()
                .constructorArguments(arguments(constructorArguments)).build());
    }

    @Override
    public Contract createContract(final Address fileId, final ContractCreateParams params) {
        Objects.requireNonNull(fileId, "fileId must not be null");
        return create(null, fileId, params);
    }

    @Override
    public Contract createContract(final byte[] contents, final ContractCreateParams params) {
        Objects.requireNonNull(contents, "contents must not be null");
        return create(contents, null, params);
    }

    private Contract create(final byte @Nullable [] bytecode, final @Nullable Address bytecodeFileId,
                            final ContractCreateParams params) {
        Objects.requireNonNull(params, "params must not be null");
        final byte[] constructorParameters = encode(() -> new AbiTuple(params.constructorArguments()).encode());
        final Long gas = params.gas();
        final ContractCreateReceipt receipt = session.execute(new ContractCreateTransaction(bytecode, bytecodeFileId,
                gas == null ? config.defaultGas() : gas, constructorParameters, params.initialBalance(),
                params.adminAuthority(), params.contractMemo(), params.autoRenewPeriod(), params.autoRenewAccount(),
                params.maxAutomaticTokenAssociations(), null, null, false));
        return new Contract(receipt.contractId());
    }

    /// Executes the call in a transaction and reads its result from the record of the transaction; the values are
    /// decoded with the result types of the function.
    @Override
    public ContractExecuteResult executeFunction(final ContractId contractId, final AbiFunction function,
            final AbiValue... arguments) {
        Objects.requireNonNull(contractId, "contractId must not be null");
        final byte[] callData = callData(function, arguments);
        final Record<ContractExecuteReceipt> record = session.executeWithRecord(
                new ContractExecuteTransaction(contractId, config.defaultGas(), null, callData));
        final ContractFunctionResult result = record.contractResult();
        if (result == null) {
            throw new ServiceException("The record of transaction " + record.transactionId()
                    + " holds no contract result", null);
        }
        return new ContractExecuteResult(decode(function, result.result()), result.result(), result.gasUsed());
    }

    @Override
    public ContractCallResult callFunction(final ContractId contractId, final AbiFunction function,
            final AbiValue... arguments) {
        final byte[] result = HexFormat.of().parseHex(strip(mirrorCall(contractId, function, arguments, false)));
        return new ContractCallResult(decode(function, result), result);
    }

    /// The values of a result, decoded with the result types of the function; none for a function without them.
    private static List<AbiValue> decode(final AbiFunction function, final byte[] result) {
        try {
            return function.outputs().isEmpty() ? List.of() : function.decodeResult(result);
        } catch (final IllegalArgumentException e) {
            throw new ServiceException("The result of " + function.signature() + " cannot be decoded", e);
        }
    }

    @Override
    public long estimateGas(final ContractId contractId, final AbiFunction function, final AbiValue... arguments) {
        final String gas = strip(mirrorCall(contractId, function, arguments, true));
        try {
            return new BigInteger(gas.isEmpty() ? "0" : gas, 16).longValueExact();
        } catch (final ArithmeticException | NumberFormatException e) {
            throw new ServiceException("The Mirror Node returned no valid gas estimate: " + gas, e);
        }
    }

    @Override
    public @Nullable Contract findById(final ContractId contractId) {
        Objects.requireNonNull(contractId, "contractId must not be null");
        final org.hiero.mirrornode.contract.Contract contract =
                session.read(mirror -> mirror.contracts().findById(contractId));
        return contract == null ? null : new Contract(contract.contractId());
    }

    @Override
    public Page<Contract> findAll() {
        return MappedPage.of(session.read(mirror -> mirror.contracts().findAll()),
                contract -> new Contract(contract.contractId()));
    }

    private String mirrorCall(final ContractId contractId, final AbiFunction function, final AbiValue[] arguments,
            final boolean estimate) {
        Objects.requireNonNull(contractId, "contractId must not be null");
        final String data = "0x" + HexFormat.of().formatHex(callData(function, arguments));
        final ContractCallRequest request =
                new ContractCallRequest(null, data, estimate, null, null, null, evmAddress(contractId), null);
        return session.read(mirror -> mirror.contracts().call(request));
    }

    private static byte[] callData(final AbiFunction function, final AbiValue[] arguments) {
        Objects.requireNonNull(function, "function must not be null");
        final List<AbiValue> values = arguments(arguments);
        return encode(() -> function.encodeCall(values));
    }

    private static byte[] encode(final java.util.function.Supplier<byte[]> encoding) {
        try {
            return encoding.get();
        } catch (final IllegalArgumentException e) {
            throw new ServiceException("The arguments do not match the types of the function: " + e.getMessage(), e);
        }
    }

    /// The EVM address of a contract: its own, or the long-zero form of its number (4 bytes shard, 8 bytes realm,
    /// 8 bytes number).
    private static EvmAddress evmAddress(final ContractId contractId) {
        final EvmAddress address = contractId.evmAddress();
        if (address != null) {
            return address;
        }
        final Long num = Objects.requireNonNull(contractId.num(), "a contract id has a number or an EVM address");
        return EvmAddress.fromBytes(ByteBuffer.allocate(20).putInt((int) contractId.shard())
                .putLong(contractId.realm()).putLong(num).array());
    }

    private static String strip(final String hex) {
        return hex.startsWith("0x") || hex.startsWith("0X") ? hex.substring(2) : hex;
    }

    private static List<AbiValue> arguments(final AbiValue... arguments) {
        Objects.requireNonNull(arguments, "arguments must not be null");
        return List.copyOf(Arrays.asList(arguments));
    }
}
