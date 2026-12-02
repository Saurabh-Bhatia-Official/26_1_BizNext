package com.biznext.erp.accounts;

import com.biznext.erp.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class AccountService {
    private static final Set<String> ALLOWED_ACCOUNT_TYPES = Set.of(
            "asset", "liability", "equity", "revenue", "income", "expense", "cash", "bank", "wallet"
    );

    private final AccountRepository repository;

    public AccountService(AccountRepository repository) {
        this.repository = repository;
    }

    public List<AccountResponse> getAccounts(Long businessId) {
        return repository.findByBusinessIdOrderByCodeAsc(businessId)
                .stream().map(AccountResponse::fromEntity).toList();
    }

    public AccountResponse createAccount(AccountRequest request) {
        if (request.businessId() == null || request.businessId() <= 0) {
            throw new ApiException("A valid business ID is required.", HttpStatus.BAD_REQUEST);
        }
        String code = request.code().trim();
        String name = request.name().trim();
        String type = normalizeType(request.type());

        if (repository.existsByBusinessIdAndCode(request.businessId(), code)) {
            throw new ApiException("Account code already exists for this business.", HttpStatus.CONFLICT);
        }
        AccountEntity entity = new AccountEntity(request.businessId(), code, name, type);
        return AccountResponse.fromEntity(repository.save(entity));
    }

    public AccountResponse updateAccount(Long businessId, Long id, AccountRequest request) {
        AccountEntity entity = repository.findById(id)
                .orElseThrow(() -> new ApiException("Account not found.", HttpStatus.NOT_FOUND));
        if (!businessId.equals(entity.getBusinessId())
                || !businessId.equals(request.businessId())) {
            throw new ApiException("Access denied: account does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        String code = request.code().trim();
        if (!code.equalsIgnoreCase(entity.getCode())
                && repository.existsByBusinessIdAndCode(businessId, code)) {
            throw new ApiException("Account code already exists for this business.", HttpStatus.CONFLICT);
        }
        entity.setCode(code);
        entity.setName(request.name().trim());
        entity.setType(normalizeType(request.type()));
        return AccountResponse.fromEntity(repository.save(entity));
    }

    public void deleteAccount(Long businessId, Long id) {
        AccountEntity entity = repository.findById(id)
                .orElseThrow(() -> new ApiException("Account not found.", HttpStatus.NOT_FOUND));
        if (!businessId.equals(entity.getBusinessId())) {
            throw new ApiException("Access denied: account does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        entity.setActive(false);
        repository.save(entity);
    }

    private static String normalizeType(String rawType) {
        String trimmed = rawType.trim();
        if (!ALLOWED_ACCOUNT_TYPES.contains(trimmed.toLowerCase(Locale.ROOT))) {
            throw new ApiException(
                    "Invalid account type. Allowed types: Asset, Liability, Equity, Revenue, Income, Expense, Cash, Bank, Wallet.",
                    HttpStatus.BAD_REQUEST);
        }
        return trimmed;
    }
}
