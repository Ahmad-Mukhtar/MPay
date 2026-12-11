package com.meowpay.service;

import com.meowpay.dto.response.ActivityItem;
import com.meowpay.mapper.ActivityMapper;
import com.meowpay.repository.TopUpRepository;
import com.meowpay.repository.TransferRepository;
import com.meowpay.repository.WithdrawalRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@Service
public class ActivityService {

    private static final Comparator<ActivityItem> NEWEST_FIRST =
            Comparator.comparing(ActivityItem::createdAt).thenComparing(item -> item.id().toString())
                    .reversed();

    private final TransferRepository transferRepository;
    private final TopUpRepository topUpRepository;
    private final WithdrawalRepository withdrawalRepository;
    private final CatService catService;

    public ActivityService(TransferRepository transferRepository, TopUpRepository topUpRepository,
                           WithdrawalRepository withdrawalRepository, CatService catService) {
        this.transferRepository = transferRepository;
        this.topUpRepository = topUpRepository;
        this.withdrawalRepository = withdrawalRepository;
        this.catService = catService;
    }

    /**
     * The newest {@code limit} transfers, top-ups and withdrawals for a cat. Each query is
     * already limited: the newest N items overall are always among the newest N of each kind,
     * so merging the lists and cutting to N is exact.
     */
    @Transactional(readOnly = true)
    public List<ActivityItem> activity(long catId, int limit) {
        catService.requireExists(catId);
        Stream<ActivityItem> transfers = transferRepository.findActivity(catId, Limit.of(limit)).stream()
                .map(ActivityMapper::fromTransfer);
        Stream<ActivityItem> topUps = topUpRepository.findActivity(catId, Limit.of(limit)).stream()
                .map(ActivityMapper::fromTopUp);
        Stream<ActivityItem> withdrawals = withdrawalRepository.findActivity(catId, Limit.of(limit)).stream()
                .map(ActivityMapper::fromWithdrawal);
        return Stream.of(transfers, topUps, withdrawals)
                .flatMap(kind -> kind)
                .sorted(NEWEST_FIRST)
                .limit(limit)
                .toList();
    }
}
