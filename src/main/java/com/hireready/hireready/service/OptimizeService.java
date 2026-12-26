package com.hireready.hireready.service;

import com.hireready.hireready.dto.request.OptimizeRequest;
import com.hireready.hireready.dto.response.OptimizeResponse;
import com.hireready.hireready.entity.OptimizationResult;
import com.hireready.hireready.entity.Resume;
import com.hireready.hireready.entity.User;
import com.hireready.hireready.exception.ResourceNotFoundException;
import com.hireready.hireready.repository.OptimizationResultRepository;
import com.hireready.hireready.repository.ResumeRepository;
import com.hireready.hireready.service.llm.LlmProvider;
import com.hireready.hireready.service.llm.LlmResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OptimizeService {

    private final OptimizationResultRepository optimizationResultRepository;
    private final ResumeRepository resumeRepository;
    private final LlmProvider llmProvider;
    private final ClaimChecker claimChecker;
    private final TransactionTemplate transaction;

    public OptimizeResponse optimize(Long resumeId, OptimizeRequest request, User currentUser){
        // fetch resume and verify it belongs to the current user
        Resume resume = resumeRepository.findByIdAndUserId(resumeId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found"));

        // send resume content + job description to the LLM; no database connection is held while we wait
        String original = resume.getContent();
        String jobDescription = request.getJobDescriptionText();
        LlmResult llmResult = llmProvider.optimize(original, jobDescription, List.of());
        List<String> unverified = claimChecker.findUnsupported(original, llmResult.optimizedText(), jobDescription);

        // give the LLM one chance to remove anything the resume doesn't support
        if (!unverified.isEmpty()) {
            LlmResult retry = llmProvider.optimize(original, jobDescription, unverified);
            List<String> retryUnverified = claimChecker.findUnsupported(original, retry.optimizedText(), jobDescription);
            if (retryUnverified.size() < unverified.size()) {
                llmResult = retry;
                unverified = retryUnverified;
            }
        }

        // save the result to the DB linked to this resume
        OptimizationResult result = OptimizationResult.builder()
                .jobDescriptionText(jobDescription)
                .optimizedText(llmResult.optimizedText())
                .matchScore(llmResult.matchScore())
                .unverifiedClaims(unverified)
                .missingRequirements(llmResult.missingRequirements())
                .build();

        // the resume may have been deleted while we waited for the LLM, so look it up again before saving
        return transaction.execute(status -> {
            result.setResume(resumeRepository.findByIdAndUserId(resumeId, currentUser.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Resume not found")));
            return toResponse(optimizationResultRepository.save(result));
        });
    }

    public List<OptimizeResponse> getHistory(Long resumeId, User currentUser){

        //first verify the resume belongs to the current user before fetching its history
        resumeRepository.findByIdAndUserId(resumeId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found"));

        return optimizationResultRepository.findAllByResumeIdOrderByCreatedAtDesc(resumeId)
                .stream()
                .map(OptimizeService::toResponse)
                .toList();
    }

    private static OptimizeResponse toResponse(OptimizationResult result){
        return OptimizeResponse.builder()
                .id(result.getId())
                .optimizedText(result.getOptimizedText())
                .matchScore(result.getMatchScore())
                .unverifiedClaims(result.getUnverifiedClaims())
                .missingRequirements(result.getMissingRequirements())
                .createdAt(result.getCreatedAt())
                .build();
    }

}
