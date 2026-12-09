package org.friesoft.porturl.config;

import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.friesoft.porturl.service.AdminService;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Aspect
@Configuration
public class YamlWriteThroughAspect {

    private static final Object EXPORT_SCHEDULED_KEY = new Object();

    private final AdminService adminService;

    public YamlWriteThroughAspect(@Lazy AdminService adminService) {
        this.adminService = adminService;
    }

    @Pointcut("execution(* org.friesoft.porturl.repositories.ApplicationRepository.save*(..)) || " +
              "execution(* org.friesoft.porturl.repositories.ApplicationRepository.delete*(..)) || " +
              "execution(* org.friesoft.porturl.repositories.CategoryRepository.save*(..)) || " +
              "execution(* org.friesoft.porturl.repositories.CategoryRepository.delete*(..)) || " +
              "execution(* org.friesoft.porturl.repositories.ApplicationCategoryLinkRepository.save*(..)) || " +
              "execution(* org.friesoft.porturl.repositories.ApplicationCategoryLinkRepository.delete*(..)) || " +
              "execution(* org.friesoft.porturl.repositories.BrandingSettingsRepository.save*(..)) || " +
              "execution(* org.friesoft.porturl.repositories.BrandingSettingsRepository.delete*(..))")
    public void repositoryMutations() {}

    @AfterReturning("repositoryMutations()")
    public void afterMutation() {
        if (adminService.isSyncing()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            if (!TransactionSynchronizationManager.hasResource(EXPORT_SCHEDULED_KEY)) {
                TransactionSynchronizationManager.bindResource(EXPORT_SCHEDULED_KEY, Boolean.TRUE);
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        if (!adminService.isSyncing()) {
                            adminService.exportToFile();
                        }
                    }

                    @Override
                    public void afterCompletion(int status) {
                        if (TransactionSynchronizationManager.hasResource(EXPORT_SCHEDULED_KEY)) {
                            TransactionSynchronizationManager.unbindResource(EXPORT_SCHEDULED_KEY);
                        }
                    }
                });
            }
        } else {
            adminService.exportToFile();
        }
    }
}
