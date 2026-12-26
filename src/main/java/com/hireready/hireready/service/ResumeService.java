package com.hireready.hireready.service;

import com.hireready.hireready.dto.response.ResumeResponse;
import com.hireready.hireready.entity.Resume;
import com.hireready.hireready.entity.User;
import com.hireready.hireready.exception.InvalidRequestException;
import com.hireready.hireready.exception.ResourceNotFoundException;
import com.hireready.hireready.repository.ResumeRepository;
import com.hireready.hireready.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ResumeService {
    // about 10 pages; longer files are not resumes and would make each AI call expensive
    private static final int MAX_RESUME_CHARACTERS = 50_000;

    private final ResumeRepository resumeRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate transaction;

    public List<ResumeResponse> getAllResume(User currentUser){
        // fetch all resumes for this user, then convert each Resume entity
        // into a ResumeResponse DTO using stream — cleaner than a manual forEach loop
        return resumeRepository.findAllByUserId(currentUser.getId())
                .stream()
                .map(resume -> ResumeResponse.builder()
                        .id(resume.getId())
                        .fileName(resume.getFileName())
                        .content(resume.getContent())
                        .isMain(resume.isMain())
                        .createdAt(resume.getCreatedAt())
                        .build())
                .toList();
    }
    public ResumeResponse getResume(Long id, User currentUser){
        Resume resume = resumeRepository.findByIdAndUserId(id, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found"));
        return ResumeResponse.builder()
                .fileName(resume.getFileName())
                .id(resume.getId())
                .content(resume.getContent())
                .isMain(resume.isMain())
                .createdAt(resume.getCreatedAt())
                .build();

    }
    public ResumeResponse uploadResume(MultipartFile file, boolean isMain, User currentUser){
        String parsedText = extractFile(file);
        Resume resume = Resume.builder()
                        .user(currentUser)
                        .content(parsedText)
                        .fileName(file.getOriginalFilename())
                        .isMain(isMain)
                        .build();

        // only one resume can be main at a time, so unset the current one in the same transaction
        Resume savedResume = transaction.execute(status -> {
            if(isMain){
                clearMain(currentUser);
            }
            return resumeRepository.save(resume);
        });
        return ResumeResponse.builder()
                .id(savedResume.getId())
                .fileName(file.getOriginalFilename())
                .content(savedResume.getContent())
                .isMain(savedResume.isMain())
                .createdAt(savedResume.getCreatedAt())
                .build();

    }

    //delete a resume
    @Transactional
    public void deleteResume(Long resumeId, User currentUser){
        //make sure the resume exists and belongs to the user
        Resume resume = resumeRepository.findByIdAndUserId(resumeId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found"));
        resumeRepository.delete(resume);
    }

    //extract the string from the uploaded pdf
    private String extractFile(MultipartFile file){
        String text;
        try(PDDocument document = Loader.loadPDF(file.getBytes())){
            text = new PDFTextStripper().getText(document);
        }
        catch (IOException | RuntimeException e){ //PDFBox throws either one when a file is corrupted, encrypted or not a PDF
            throw new InvalidRequestException("We couldn't read this file. Upload a PDF that opens without a password.");
        }
        if(text.isBlank()){
            throw new InvalidRequestException("This PDF has no readable text. If it's a scan, upload a version exported from a word processor.");
        }
        if(text.length() > MAX_RESUME_CHARACTERS){
            throw new InvalidRequestException("This PDF is too long to be a resume. The limit is " + MAX_RESUME_CHARACTERS + " characters of text.");
        }
        return text.replace("\u0000", ""); //PostgreSQL can't store null characters
    }

    // Locking the user's row makes simultaneous requests take turns. The database also enforces the rule
    // with the one_main_resume_per_user index.
    private void clearMain(User user){
        userRepository.findByIdForUpdate(user.getId());
        resumeRepository.clearMain(user.getId());
    }

    @Transactional
    public ResumeResponse setResumeMain(Long resumeId, User user){
        Resume resume = resumeRepository.findByIdAndUserId(resumeId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Resume does not exist"));
        clearMain(user);
        resume.setMain(true);
        Resume saved = resumeRepository.save(resume);
        return ResumeResponse.builder()
                .id(saved.getId())
                .fileName(saved.getFileName())
                .content(saved.getContent())
                .isMain(saved.isMain())
                .createdAt(saved.getCreatedAt())
                .build();
    }
}
