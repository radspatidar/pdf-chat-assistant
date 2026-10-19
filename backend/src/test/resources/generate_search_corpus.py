import os
from reportlab.lib.pagesizes import letter
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont

def create_search_corpus(output_path):
    font_path = "C:/Windows/Fonts/Nirmala.ttc"
    pdfmetrics.registerFont(TTFont("Nirmala", font_path, subfontIndex=0))

    doc = SimpleDocTemplate(
        output_path,
        pagesize=letter,
        rightMargin=54, leftMargin=54, topMargin=54, bottomMargin=54
    )

    styles = getSampleStyleSheet()
    title_style = ParagraphStyle(
        'DocTitle',
        parent=styles['Heading1'],
        fontName='Nirmala',
        fontSize=18,
        leading=22,
        spaceAfter=12
    )
    heading_style = ParagraphStyle(
        'DocHeading',
        parent=styles['Heading2'],
        fontName='Nirmala',
        fontSize=14,
        leading=18,
        spaceAfter=8
    )
    body_style = ParagraphStyle(
        'DocBody',
        parent=styles['Normal'],
        fontName='Nirmala',
        fontSize=11,
        leading=16,
        spaceAfter=10
    )

    story = []

    # =========================================================================
    # PAGE 1: Spring Boot, Microservices & Dispatch Architecture
    # =========================================================================
    story.append(Paragraph("1. Enterprise Architecture & System Components", title_style))
    story.append(Paragraph(
        "Spring Boot provides dependency injection and inversion of control for enterprise Java applications. "
        "By packaging opinionated starters and embedded Tomcat web servers, Spring Boot enables developers "
        "to bootstrap resilient REST APIs rapidly. All microservice deployments are tagged with identifier "
        "<b>SYS-BOOT-9021</b> to track cluster topology.",
        body_style
    ))
    story.append(Paragraph(
        "PostgreSQL stores relational data alongside dense vector embeddings using the pgvector extension. "
        "Our transactional data access layer connects via HikariCP connection pools configured with timeout "
        "code <b>ERR_AUTH_TIMEOUT_881</b>. In-flight requests are logged with distributed tracing tags.",
        body_style
    ))
    story.append(Paragraph(
        "The Emergency Medical Dispatch unit coordinates ambulance routing across urban healthcare hubs. "
        "Each active ambulance unit is provisioned with status code <b>AMB-DISPATCH-404</b>. The emergency medical "
        "dispatch protocol requires ambulance units to maintain an average response latency under eight minutes "
        "during high congestion hours.",
        body_style
    ))
    story.append(Spacer(1, 150)) # Force page break

    # =========================================================================
    # PAGE 2: Hindi Technical Specifications (Database, Backups, Encryption)
    # =========================================================================
    story.append(Paragraph("2. डेटाबेस प्रतिकृति, बैकअप और सुरक्षा विनिर्देश", title_style))
    story.append(Paragraph(
        "डेटाबेस प्रतिकृति और बैकअप नीति: पोस्टग्रेएसक्यूएल डेटाबेस रात बारह बजे (12:00 AM) स्वचालित रूप से "
        "पूर्ण बैकअप लेता है। दैनिक बैकअप आर्काइव को भौगोलिक रूप से अलग क्लाउड स्टोरेज में स्थानांतरित किया जाता है। "
        "प्रतिकृति क्लस्टर को <b>DB-REPLICA-PG18</b> पहचानकर्ता सौंपा गया है।",
        body_style
    ))
    story.append(Paragraph(
        "डेटा सुरक्षा और उपयोगकर्ता प्रमाणीकरण: सभी संवेदनशील पासवर्ड बीक्रिप्ट (BCrypt) हैशिंग एल्गोरिथ्म "
        "का उपयोग करके संग्रहीत किए जाते हैं, जिसमें साल्ट राउंड 12 निर्धारित है। डेटाबेस में संग्रहीत सभी "
        "व्यक्तिगत स्वास्थ्य रिकॉर्ड्स को एईएस-256 (AES-256) एन्क्रिप्शन मानकों के तहत सुरक्षित रखा जाता है।",
        body_style
    ))
    story.append(Paragraph(
        "नेटवर्क विफलता की स्थिति में, स्वचालित विफलता पुनर्प्राप्ति प्रणाली तीस सेकंड के भीतर द्वितीयक "
        "डेटाबेस नोड को सक्रिय कर देती है, जिससे शून्य डेटा हानि सुनिश्चित होती है।",
        body_style
    ))
    story.append(Spacer(1, 150)) # Force page break

    # =========================================================================
    # PAGE 3: Chunk Boundary & Cryptographic Protocol
    # =========================================================================
    story.append(Paragraph("3. Cryptographic Vault Recovery & Chunk Boundary Protocols", title_style))
    story.append(Paragraph(
        "Under standard operational procedures, system state changes are persisted sequentially across write-ahead logs. "
        "However, catastrophic hardware failures necessitate manual activation of the emergency cryptographic recovery protocol. "
        "To execute a critical cryptographic vault recovery, two authorized system administrators must authenticate simultaneously.",
        body_style
    ))
    story.append(Paragraph(
        "The secondary master key must be verified within ninety seconds, or the entire encrypted partition enters irreversible "
        "hardware lockdown state, permanently sealing all decryption key rings until factory level zeroization.",
        body_style
    ))
    story.append(Paragraph(
        "Hybrid Search Infrastructure: Vector similarity search uses hierarchical navigable small world (HNSW) graphs "
        "measuring cosine distance. Full-text search leverages PostgreSQL tsvector indexing with ts_rank_cd ranking "
        "to deliver millisecond retrieval across thousands of document segments.",
        body_style
    ))

    doc.build(story)
    print(f"Generated {output_path} successfully ({os.path.getsize(output_path)} bytes)")

if __name__ == "__main__":
    out_dir = "d:/PDF CHAT ASSISTANT/test-files"
    os.makedirs(out_dir, exist_ok=True)
    target = os.path.join(out_dir, "search_test_corpus.pdf")
    create_search_corpus(target)
